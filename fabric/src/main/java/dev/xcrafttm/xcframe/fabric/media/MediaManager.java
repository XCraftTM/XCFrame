package dev.xcrafttm.xcframe.fabric.media;

import com.mojang.blaze3d.platform.NativeImage;
import dev.xcrafttm.xcframe.common.media.ChunkAssembler;
import dev.xcrafttm.xcframe.common.media.DecodedMedia;
import dev.xcrafttm.xcframe.common.media.MediaDecoder;
import dev.xcrafttm.xcframe.common.protocol.packet.MediaChunkPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.MediaRequestPacket;
import dev.xcrafttm.xcframe.fabric.ClientConfig;
import dev.xcrafttm.xcframe.fabric.XCFrameClient;
import dev.xcrafttm.xcframe.fabric.net.ClientNetwork;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Loads media for the renderer: disk cache first, otherwise a {@code media_request} to the server; then decodes off
 * the render thread and uploads a few textures per tick. Unused media is unloaded when the texture budget is full or
 * after a while, and reloaded from the disk cache when needed again.
 */
public final class MediaManager {

    /** Unload media nobody looked at for this long. */
    private static final long IDLE_UNLOAD_MS = 5 * 60_000;
    /** Retry failed media after this long. */
    private static final long RETRY_MS = 60_000;
    /** GPU upload budget per client tick. */
    private static final long UPLOAD_BYTES_PER_TICK = 24L * 1024 * 1024;

    public enum State { LOADING, DOWNLOADING, UPLOADING, READY, FAILED }

    /** One media file as the renderer sees it. Render thread only. */
    public static final class Media {
        final String hash;
        State state = State.LOADING;
        long lastUsed;
        long failedAt;
        @Nullable ChunkAssembler assembler;
        final Deque<List<NativeImage>> pending = new ArrayDeque<>();
        final List<Identifier> frames = new ArrayList<>();
        int[] delays = {0};
        int width;
        int height;
        int frameCount;
        boolean translucent;
        long bytes;
        int receivedChunks;
        int totalChunks;

        Media(String hash) {
            this.hash = hash;
        }

        public State state() {
            return state;
        }

        public boolean drawable() {
            return !frames.isEmpty();
        }

        public boolean translucent() {
            return translucent;
        }

        public int[] delays() {
            return delays;
        }

        /** Texture for a frame index; frames still uploading fall back to the newest uploaded one. */
        public Identifier frame(int index) {
            return frames.get(Math.min(index, frames.size() - 1));
        }

        public int frameCount() {
            return frameCount;
        }

        /** 0..1 while downloading, for progress hints. */
        public float progress() {
            return totalChunks == 0 ? 0 : (float) receivedChunks / totalChunks;
        }
    }

    private final Map<String, Media> media = new HashMap<>();
    private final ClientNetwork network;
    private final MediaCache cache;
    private final ClientConfig config;
    private final ExecutorService workers;
    private long usedBytes;

    public MediaManager(ClientNetwork network, MediaCache cache, ClientConfig config, ExecutorService workers) {
        this.network = network;
        this.cache = cache;
        this.config = config;
        this.workers = workers;
    }

    /** Returns the media, starting to load it if needed. Call every frame it is visible. */
    public Media get(String hash) {
        Media m = media.get(hash);
        long now = System.currentTimeMillis();
        if (m != null && m.state == State.FAILED && now - m.failedAt > RETRY_MS) {
            media.remove(hash);
            m = null;
        }
        if (m == null) {
            m = new Media(hash);
            media.put(hash, m);
            load(m);
        }
        m.lastUsed = now;
        return m;
    }

    private void load(Media m) {
        workers.execute(() -> {
            byte[] data = null;
            if (cache.has(m.hash)) {
                try {
                    data = cache.read(m.hash);
                } catch (IOException e) {
                    XCFrameClient.LOGGER.warn("{}", e.getMessage());
                }
            }
            if (data == null) {
                Minecraft.getInstance().execute(() -> {
                    if (media.get(m.hash) == m) {
                        m.state = State.DOWNLOADING;
                        network.send(new MediaRequestPacket(m.hash));
                    }
                });
                return;
            }
            decode(m, data);
        });
    }

    /** Called on the render thread for every {@code media_chunk}. */
    public void onChunk(MediaChunkPacket packet) {
        Media m = media.get(packet.hash());
        if (m == null || m.state != State.DOWNLOADING) {
            return;
        }
        if (packet.total() == 0) {
            fail(m, "The server does not have media " + packet.hash());
            return;
        }
        try {
            if (m.assembler == null) {
                long max = (long) config.maxTextureSize * config.maxTextureSize * 4L * 4L + (256L << 20);
                m.assembler = new ChunkAssembler(packet.hash(), packet.total(), packet.totalSize(), max);
                m.totalChunks = packet.total();
            }
            boolean done = m.assembler.accept(packet.index(), packet.data());
            m.receivedChunks = m.assembler.receivedChunks();
            if (!done) {
                return;
            }
        } catch (IllegalArgumentException e) {
            fail(m, "Bad download of " + packet.hash() + ": " + e.getMessage());
            return;
        }
        ChunkAssembler assembler = m.assembler;
        m.assembler = null;
        m.state = State.LOADING;
        workers.execute(() -> {
            byte[] data;
            try {
                data = assembler.assemble();
                cache.write(m.hash, data);
            } catch (IllegalArgumentException | IllegalStateException | IOException e) {
                Minecraft.getInstance().execute(() -> fail(m, "Download of " + m.hash + " failed: " + e.getMessage()));
                return;
            }
            decode(m, data);
        });
    }

    /** Worker thread: decode, check the client's own limits, build mip chains, then hand over for upload. */
    private void decode(Media m, byte[] data) {
        try {
            long maxPixels = config.textureMemoryMb * 1024L * 1024L / 6;
            DecodedMedia decoded = MediaDecoder.decode(data, config.maxTextureSize, config.maxGifFrames, maxPixels);
            boolean translucent = false;
            List<List<NativeImage>> levels = new ArrayList<>();
            for (int[] frame : decoded.frames()) {
                translucent |= hasPartialAlpha(frame);
                levels.add(MediaTexture.buildMips(frame, decoded.width(), decoded.height()));
            }
            boolean partial = translucent;
            Minecraft.getInstance().execute(() -> {
                if (media.get(m.hash) != m) {
                    levels.forEach(list -> list.forEach(NativeImage::close));
                    return;
                }
                m.width = decoded.width();
                m.height = decoded.height();
                m.delays = decoded.delaysMs();
                m.frameCount = decoded.frames().size();
                m.translucent = partial;
                m.pending.addAll(levels);
                m.state = State.UPLOADING;
            });
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            Minecraft.getInstance().execute(() -> fail(m, "Cannot show media " + m.hash + ": " + e.getMessage()));
        }
    }

    private static boolean hasPartialAlpha(int[] argb) {
        for (int p : argb) {
            int a = p >>> 24;
            if (a > 0 && a < 255) {
                return true;
            }
        }
        return false;
    }

    private void fail(Media m, String message) {
        XCFrameClient.LOGGER.warn(message);
        m.state = State.FAILED;
        m.failedAt = System.currentTimeMillis();
        m.assembler = null;
        m.pending.forEach(list -> list.forEach(NativeImage::close));
        m.pending.clear();
    }

    /** Render thread, once per client tick: GPU uploads within budget, then unloading. */
    public void tick() {
        long budget = UPLOAD_BYTES_PER_TICK;
        var textures = Minecraft.getInstance().getTextureManager();
        for (Media m : media.values()) {
            while (m.state == State.UPLOADING && !m.pending.isEmpty() && budget > 0) {
                List<NativeImage> mips = m.pending.pollFirst();
                Identifier id = Identifier.fromNamespaceAndPath("xcframe", "media/" + m.hash + "/" + m.frames.size());
                MediaTexture texture = new MediaTexture("XCFrame " + m.hash.substring(0, 8) + "#" + m.frames.size(),
                        mips);
                textures.register(id, texture);
                m.frames.add(id);
                m.bytes += texture.bytes();
                usedBytes += texture.bytes();
                budget -= texture.bytes();
            }
            if (m.state == State.UPLOADING && m.pending.isEmpty()) {
                m.state = State.READY;
            }
        }
        evict();
    }

    private void evict() {
        long now = System.currentTimeMillis();
        long limit = config.textureMemoryMb * 1024L * 1024L;
        Iterator<Media> it = media.values().iterator();
        while (it.hasNext()) {
            Media m = it.next();
            if (m.state != State.DOWNLOADING && now - m.lastUsed > IDLE_UNLOAD_MS) {
                release(m);
                it.remove();
            }
        }
        if (usedBytes <= limit) {
            return;
        }
        List<Media> byAge = new ArrayList<>(media.values());
        byAge.sort((a, b) -> Long.compare(a.lastUsed, b.lastUsed));
        for (Media m : byAge) {
            if (usedBytes <= limit) {
                break;
            }
            // Never drop what was drawn in the last second: that would reload it every frame.
            if (m.drawable() && now - m.lastUsed > 1000) {
                release(m);
                media.remove(m.hash);
            }
        }
    }

    private void release(Media m) {
        var textures = Minecraft.getInstance().getTextureManager();
        for (Identifier id : m.frames) {
            textures.release(id);
        }
        usedBytes -= m.bytes;
        m.frames.clear();
        m.bytes = 0;
        m.pending.forEach(list -> list.forEach(NativeImage::close));
        m.pending.clear();
    }

    /** Frees everything (disconnect). Files stay in the disk cache. */
    public void clear() {
        media.values().forEach(this::release);
        media.clear();
        usedBytes = 0;
    }

    public long usedBytes() {
        return usedBytes;
    }

    public int loadedCount() {
        return media.size();
    }
}

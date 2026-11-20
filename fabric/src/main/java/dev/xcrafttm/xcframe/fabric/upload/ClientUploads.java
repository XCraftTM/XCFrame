package dev.xcrafttm.xcframe.fabric.upload;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import dev.xcrafttm.xcframe.common.media.ChunkAssembler;
import dev.xcrafttm.xcframe.common.media.Sha256;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadBeginPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadChunkPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadEndPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadResultPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.WelcomePacket;
import dev.xcrafttm.xcframe.fabric.net.ClientNetwork;
import dev.xcrafttm.xcframe.fabric.state.ServerInfo;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/** Sends one file to the server in {@code upload_chunk}s, a few per tick, and reports progress and the result. */
public final class ClientUploads {

    /** Chunks per client tick: 8 × 24 KiB × 20 ≈ 3.8 MiB/s, gentle on the connection. */
    private static final int CHUNKS_PER_TICK = 8;

    /** State of the running upload, read by the upload screen. */
    public static final class Upload {
        final int id;
        final byte[] data;
        final int total;
        int next;
        boolean finished;
        @Nullable UploadResultPacket result;
        final Consumer<UploadResultPacket> onResult;

        Upload(int id, byte[] data, Consumer<UploadResultPacket> onResult) {
            this.id = id;
            this.data = data;
            this.total = ChunkAssembler.chunkCount(data.length, XCFrameConstants.UPLOAD_CHUNK_SIZE);
            this.onResult = onResult;
        }

        public float progress() {
            return total == 0 ? 0 : (float) next / total;
        }

        public boolean finished() {
            return finished;
        }
    }

    private final ClientNetwork network;
    private final ServerInfo server;
    private int nextId = 1;
    private @Nullable Upload current;

    public ClientUploads(ClientNetwork network, ServerInfo server, ExecutorService workers) {
        this.network = network;
        this.server = server;
    }

    public @Nullable Upload current() {
        return current;
    }

    /** Starts an upload. Returns null if one is already running. */
    public @Nullable Upload start(String fileName, byte[] data, Consumer<UploadResultPacket> onResult) {
        if (current != null && !current.finished) {
            return null;
        }
        Upload upload = new Upload(nextId++, data, onResult);
        current = upload;
        network.send(new UploadBeginPacket(upload.id, fileName.length() > 200 ? fileName.substring(0, 200) : fileName,
                data.length, Sha256.hex(data)));
        return upload;
    }

    public long maxBytes() {
        WelcomePacket welcome = server.welcome();
        return welcome == null ? 0 : welcome.maxUploadBytes();
    }

    public boolean allowed() {
        WelcomePacket welcome = server.welcome();
        return welcome != null && welcome.uploadsAllowed();
    }

    public void tick() {
        Upload upload = current;
        if (upload == null || upload.finished || upload.next >= upload.total) {
            return;
        }
        for (int i = 0; i < CHUNKS_PER_TICK && upload.next < upload.total; i++) {
            int from = upload.next * XCFrameConstants.UPLOAD_CHUNK_SIZE;
            int to = Math.min(upload.data.length, from + XCFrameConstants.UPLOAD_CHUNK_SIZE);
            network.send(new UploadChunkPacket(upload.id, upload.next, Arrays.copyOfRange(upload.data, from, to)));
            upload.next++;
        }
        if (upload.next >= upload.total) {
            network.send(new UploadEndPacket(upload.id));
        }
    }

    public void onResult(UploadResultPacket packet) {
        Upload upload = current;
        if (upload == null || upload.id != packet.uploadId()) {
            return;
        }
        upload.finished = true;
        upload.result = packet;
        upload.onResult.accept(packet);
    }

    public void reset() {
        current = null;
    }
}

package dev.xcrafttm.xcframe.paper.fallback;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMapData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import dev.xcrafttm.xcframe.common.media.DecodedMedia;
import dev.xcrafttm.xcframe.common.media.MediaDecoder;
import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.frame.Frame;
import dev.xcrafttm.xcframe.paper.frame.FrameManager;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.sync.FrameViewer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Map fallback for players without the mod, Yamipa style: per wall block a packet-only invisible item frame holding
 * a filled map with a fake map id. Nothing exists on the server or in the world. GIFs cycle map ids on a timer. Map
 * data is queued per player and sent within the configured KiB/s.
 */
public final class MapViewer implements FrameViewer, AutoCloseable {

    /** Fake ids far above anything vanilla hands out. */
    private static final int MAP_ID_BASE = 1_500_000_000;
    private static final int ENTITY_ID_BASE = 1_900_000_000;
    private static final int ENTITY_ID_MAX = 2_100_000_000;
    private static final AtomicInteger MAP_IDS = new AtomicInteger(MAP_ID_BASE);
    private static final AtomicInteger ENTITY_IDS = new AtomicInteger(ENTITY_ID_BASE);
    private static final int MAP_PACKET_BYTES = MapRender.SIZE * MapRender.SIZE + 32;
    /** Budget of maps per frame (tiles × animation frames), keeps memory and bandwidth sane. */
    private static final int MAX_MAPS_PER_FRAME = 1500;

    /**
     * Position-independent rendered maps for one visual shape. Frames with the same media, facing, rotation, size,
     * offset and fit share one {@code Rendered} (and its map ids) across the whole server.
     */
    private static final class Rendered {
        final String key;
        /** Tiles store relative offsets (dx, dy, dz) from the frame anchor. */
        final MapRender.Result result;
        final int[][] mapIds; // [tile][frame]

        Rendered(String key, MapRender.Result result) {
            this.key = key;
            this.result = result;
            int tiles = result.tiles().size();
            this.mapIds = new int[tiles][result.frames()];
            for (int t = 0; t < tiles; t++) {
                for (int f = 0; f < result.frames(); f++) {
                    mapIds[t][f] = MAP_IDS.incrementAndGet();
                }
            }
        }
    }

    /** Per-player entity instance of one frame. */
    private static final class Instance {
        final Rendered rendered;
        final int[] entityIds;
        final UUID[] entityUuids;
        boolean spawned;
        int lastFrame = -1;

        Instance(Rendered rendered) {
            this.rendered = rendered;
            int tiles = rendered.result.tiles().size();
            this.entityIds = new int[tiles];
            this.entityUuids = new UUID[tiles];
            for (int t = 0; t < tiles; t++) {
                entityIds[t] = nextEntityId();
                entityUuids[t] = UUID.randomUUID();
            }
        }
    }

    /** Per player: what was sent, what is shown, and the send queue. */
    private static final class Viewer {
        final Set<Integer> sentMaps = new HashSet<>();
        final Map<UUID, Instance> shown = new LinkedHashMap<>();
        /** Fake item-frame entity id -> frame id, read on Netty thread when players interact with fallback frames. */
        final Map<Integer, UUID> entityToFrame = new ConcurrentHashMap<>();
        final Set<UUID> waiting = new HashSet<>();
        final Deque<Runnable> queue = new ArrayDeque<>();
        final Deque<Integer> queueCost = new ArrayDeque<>();
        double budget;
    }

    private final XCFramePlugin plugin;
    private final FrameManager frames;
    private final MediaLibrary library;
    private final BiConsumer<Player, UUID> onShiftRightClick;
    private final ExecutorService renderer;
    private final Map<String, Rendered> cache = new HashMap<>();
    private final Map<String, CompletableFuture<Rendered>> rendering = new HashMap<>();
    private final Map<UUID, Viewer> viewers = new ConcurrentHashMap<>();
    private final PacketListenerCommon interactListener;
    private final int taskId;

    public MapViewer(XCFramePlugin plugin, FrameManager frames, MediaLibrary library,
                     BiConsumer<Player, UUID> onShiftRightClick) {
        this.plugin = plugin;
        this.frames = frames;
        this.library = library;
        this.onShiftRightClick = onShiftRightClick;
        this.renderer = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "XCFrame-MapRender");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
        this.interactListener = PacketEvents.getAPI().getEventManager().registerListener(new PacketListenerAbstract(
                PacketListenerPriority.NORMAL) {
            @Override
            public void onPacketReceive(PacketReceiveEvent event) {
                if (event.getPacketType() != PacketType.Play.Client.INTERACT_ENTITY) {
                    return;
                }
                UUID playerId = event.getUser().getUUID();
                if (playerId == null) {
                    return;
                }
                Viewer v = viewers.get(playerId);
                if (v == null || v.entityToFrame.isEmpty()) {
                    return;
                }
                WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
                UUID frameId = v.entityToFrame.get(packet.getEntityId());
                if (frameId == null) {
                    return;
                }
                event.setCancelled(true);
                WrapperPlayClientInteractEntity.InteractAction action = packet.getAction();
                boolean rightClick = action == WrapperPlayClientInteractEntity.InteractAction.INTERACT
                        || action == WrapperPlayClientInteractEntity.InteractAction.INTERACT_AT;
                if (rightClick && packet.getHand() == InteractionHand.MAIN_HAND) {
                    boolean sneaking = packet.isSneaking().orElse(false);
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player player = Bukkit.getPlayer(playerId);
                        if (player != null && player.isOnline() && (sneaking || player.isSneaking())) {
                            onShiftRightClick.accept(player, frameId);
                        }
                    });
                }
            }
        });
        this.taskId = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1).getTaskId();
    }

    private static int nextEntityId() {
        return ENTITY_IDS.updateAndGet(id -> id >= ENTITY_ID_MAX ? ENTITY_ID_BASE : id + 1);
    }

    private static String key(Frame f) {
        return f.mediaHash() + "|" + f.facing() + "|" + f.rotation() + "|"
                + f.width() + "x" + f.height() + "|" + f.offsetU() + "," + f.offsetV() + "|" + f.fit();
    }

    private Viewer viewer(Player player) {
        return viewers.computeIfAbsent(player.getUniqueId(), id -> new Viewer());
    }

    // ---- FrameViewer --------------------------------------------------------------------------------------------

    @Override
    public void sync(Player player, String world, Collection<Frame> list) {
        Viewer v = viewer(player);
        v.sentMaps.clear(); // new level on the client: map data is gone
        v.shown.clear();
        v.entityToFrame.clear();
        v.waiting.clear();
        v.queue.clear();
        v.queueCost.clear();
        for (Frame frame : list) {
            MediaInfo media = library.byHash(frame.mediaHash());
            if (media != null) {
                show(player, frame, media);
            }
        }
    }

    @Override
    public void show(Player player, Frame frame, MediaInfo media) {
        Viewer v = viewer(player);
        Rendered rendered = cache.get(key(frame));
        if (rendered != null) {
            spawn(player, v, frame, rendered);
            return;
        }
        v.waiting.add(frame.id());
        render(frame, media).thenAccept(done -> Bukkit.getScheduler().runTask(plugin, () -> {
            Viewer current = viewers.get(player.getUniqueId());
            if (current == null || !player.isOnline() || !current.waiting.remove(frame.id())) {
                return;
            }
            Frame latest = frames.get(frame.id());
            if (latest != null && key(latest).equals(done.key)) {
                spawn(player, current, latest, done);
            }
        }));
    }

    @Override
    public void update(Player player, Frame old, Frame now, MediaInfo media) {
        hide(player, old);
        show(player, now, media);
    }

    @Override
    public void hide(Player player, Frame frame) {
        Viewer v = viewers.get(player.getUniqueId());
        if (v == null) {
            return;
        }
        v.waiting.remove(frame.id());
        Instance inst = v.shown.remove(frame.id());
        if (inst != null) {
            for (int entityId : inst.entityIds) {
                v.entityToFrame.remove(entityId);
            }
            if (inst.spawned) {
                send(player, new WrapperPlayServerDestroyEntities(inst.entityIds));
            }
        }
    }

    @Override
    public void reset(Player player) {
        viewers.remove(player.getUniqueId());
    }

    // ---- rendering ----------------------------------------------------------------------------------------------

    private CompletableFuture<Rendered> render(Frame frame, MediaInfo media) {
        String key = key(frame);
        CompletableFuture<Rendered> running = rendering.get(key);
        if (running != null) {
            return running;
        }
        int maxFrames = plugin.config().fallbackGifMaxFrames();
        boolean dither = plugin.config().dithering();
        // Anchor at (0, 0, 0) so tile coordinates are relative offsets and identical shapes share rendered maps.
        MapRender.Shape shape = new MapRender.Shape(0, 0, 0, frame.facing(), frame.rotation(),
                frame.width(), frame.height(), frame.offsetU(), frame.offsetV(), frame.fit());
        CompletableFuture<Rendered> future = CompletableFuture.supplyAsync(() -> {
            try {
                byte[] data = library.read(media);
                DecodedMedia decoded = MediaDecoder.decode(data, 8192, 5000, Long.MAX_VALUE);
                return new Rendered(key, MapRender.render(shape, decoded, maxFrames, MAX_MAPS_PER_FRAME, dither));
            } catch (Exception e) {
                throw new IllegalStateException(e.getMessage(), e);
            }
        }, renderer);
        rendering.put(key, future);
        future.whenComplete((done, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
            rendering.remove(key);
            if (error != null) {
                plugin.getLogger().warning("Map fallback for " + media.name() + " failed: " + error.getMessage());
            } else {
                cache.put(key, done);
                trimCache();
            }
        }));
        return future;
    }

    private void trimCache() {
        if (cache.size() <= 256) {
            return;
        }
        Set<String> used = new HashSet<>();
        viewers.values().forEach(v -> v.shown.values().forEach(inst -> used.add(inst.rendered.key)));
        cache.keySet().removeIf(k -> !used.contains(k));
    }

    // ---- packets ------------------------------------------------------------------------------------------------

    private void spawn(Player player, Viewer v, Frame frame, Rendered r) {
        Instance inst = new Instance(r);
        v.shown.put(frame.id(), inst);
        for (int t = 0; t < r.result.tiles().size(); t++) {
            MapRender.Tile tile = r.result.tiles().get(t);
            for (int f = 0; f < r.result.frames(); f++) {
                int mapId = r.mapIds[t][f];
                if (v.sentMaps.add(mapId)) {
                    byte[] colors = tile.colors()[f];
                    enqueue(v, MAP_PACKET_BYTES, () -> send(player, new WrapperPlayServerMapData(mapId, (byte) 0,
                            false, true, null, MapRender.SIZE, MapRender.SIZE, 0, 0, colors)));
                }
            }
        }
        // Entities after the maps, so frames never show up empty.
        enqueue(v, 64, () -> {
            if (v.shown.get(frame.id()) != inst) {
                return;
            }
            Frame latest = frames.get(frame.id());
            if (latest == null) {
                v.shown.remove(frame.id());
                return;
            }
            int frameIndex = r.result.frames() > 1
                    ? DecodedMedia.frameAt(r.result.delaysMs(), System.currentTimeMillis() - latest.animStart())
                    : 0;
            boolean glow = latest.fullBright();
            for (int t = 0; t < r.result.tiles().size(); t++) {
                MapRender.Tile tile = r.result.tiles().get(t);
                Vector3d pos = new Vector3d(
                        latest.x() + tile.x() + latest.facing().dx(),
                        latest.y() + tile.y() + latest.facing().dy(),
                        latest.z() + tile.z() + latest.facing().dz());
                send(player, new WrapperPlayServerSpawnEntity(inst.entityIds[t], Optional.of(inst.entityUuids[t]),
                        glow ? EntityTypes.GLOW_ITEM_FRAME : EntityTypes.ITEM_FRAME, pos, 0f, 0f, 0f,
                        latest.facing().ordinal(), Optional.empty()));
                send(player, metadata(inst.entityIds[t], r.mapIds[t][frameIndex]));
                v.entityToFrame.put(inst.entityIds[t], frame.id());
            }
            inst.spawned = true;
            inst.lastFrame = frameIndex;
        });
    }

    private static WrapperPlayServerEntityMetadata metadata(int entityId, int mapId) {
        ItemStack map = ItemStack.builder().type(ItemTypes.FILLED_MAP).amount(1)
                .component(ComponentTypes.MAP_ID, mapId).build();
        List<EntityData<?>> data = new ArrayList<>(3);
        data.add(new EntityData<>(0, EntityDataTypes.BYTE, (byte) 0x20)); // invisible frame
        data.add(new EntityData<>(9, EntityDataTypes.ITEMSTACK, map)); // ItemFrame.DATA_ITEM (26.3)
        data.add(new EntityData<>(10, EntityDataTypes.INT, 0)); // ItemFrame.DATA_ROTATION
        return new WrapperPlayServerEntityMetadata(entityId, data);
    }

    private static WrapperPlayServerEntityMetadata mapOnly(int entityId, int mapId) {
        ItemStack map = ItemStack.builder().type(ItemTypes.FILLED_MAP).amount(1)
                .component(ComponentTypes.MAP_ID, mapId).build();
        return new WrapperPlayServerEntityMetadata(entityId,
                List.of(new EntityData<>(9, EntityDataTypes.ITEMSTACK, map)));
    }

    private static void send(Player player, PacketWrapper<?> packet) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, packet);
    }

    private static void enqueue(Viewer v, int cost, Runnable task) {
        v.queue.addLast(task);
        v.queueCost.addLast(cost);
    }

    // ---- tick: send queue and GIF animation ---------------------------------------------------------------------

    private void tick() {
        double perTick = plugin.config().sendRateKib() * 1024.0 / 20.0;
        for (Map.Entry<UUID, Viewer> entry : viewers.entrySet()) {
            Viewer v = entry.getValue();
            if (v.queue.isEmpty()) {
                v.budget = 0;
                continue;
            }
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                continue;
            }
            v.budget = Math.min(v.budget + perTick, perTick * 20);
            while (!v.queue.isEmpty() && (v.budget >= v.queueCost.peekFirst() || v.budget >= perTick * 20)) {
                v.budget -= v.queueCost.pollFirst();
                v.queue.pollFirst().run();
            }
        }
        animate();
    }

    private void animate() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Viewer> entry : viewers.entrySet()) {
            Player player = null;
            for (Map.Entry<UUID, Instance> shown : entry.getValue().shown.entrySet()) {
                Instance inst = shown.getValue();
                if (!inst.spawned || inst.rendered.result.frames() <= 1) {
                    continue;
                }
                Frame frame = frames.get(shown.getKey());
                if (frame == null) {
                    continue;
                }
                int index = DecodedMedia.frameAt(inst.rendered.result.delaysMs(), now - frame.animStart());
                if (index == inst.lastFrame) {
                    continue;
                }
                if (player == null) {
                    player = Bukkit.getPlayer(entry.getKey());
                    if (player == null) {
                        break;
                    }
                }
                inst.lastFrame = index;
                for (int t = 0; t < inst.entityIds.length; t++) {
                    send(player, mapOnly(inst.entityIds[t], inst.rendered.mapIds[t][index]));
                }
            }
        }
    }

    @Override
    public void close() {
        Bukkit.getScheduler().cancelTask(taskId);
        PacketEvents.getAPI().getEventManager().unregisterListener(interactListener);
        renderer.shutdownNow();
    }
}

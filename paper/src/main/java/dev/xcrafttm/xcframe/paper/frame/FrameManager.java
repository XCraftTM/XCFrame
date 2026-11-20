package dev.xcrafttm.xcframe.paper.frame;

import dev.xcrafttm.xcframe.common.geometry.Vec3;
import dev.xcrafttm.xcframe.paper.storage.FrameStore;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * All placed frames, kept in memory (indexed by world) and persisted through {@link FrameStore}. Main thread only.
 */
public final class FrameManager {

    private final FrameStore store;
    private final Map<UUID, Frame> byId = new LinkedHashMap<>();
    private final Map<String, Map<UUID, Frame>> byWorld = new LinkedHashMap<>();

    public FrameManager(FrameStore store) throws SQLException {
        this.store = store;
        for (Frame frame : store.loadAll()) {
            index(frame);
        }
    }

    private void index(Frame frame) {
        Frame old = byId.put(frame.id(), frame);
        if (old != null && !old.world().equals(frame.world())) {
            byWorld.getOrDefault(old.world(), new LinkedHashMap<>()).remove(old.id());
        }
        byWorld.computeIfAbsent(frame.world(), w -> new LinkedHashMap<>()).put(frame.id(), frame);
    }

    public int size() {
        return byId.size();
    }

    public @Nullable Frame get(UUID id) {
        return byId.get(id);
    }

    public Collection<Frame> all() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public Collection<Frame> inWorld(String world) {
        Map<UUID, Frame> frames = byWorld.get(world);
        return frames == null ? List.of() : Collections.unmodifiableCollection(frames.values());
    }

    public void put(Frame frame) {
        index(frame);
        store.save(frame);
    }

    public @Nullable Frame remove(UUID id) {
        Frame frame = byId.remove(id);
        if (frame != null) {
            Map<UUID, Frame> world = byWorld.get(frame.world());
            if (world != null) {
                world.remove(id);
            }
            store.delete(id);
        }
        return frame;
    }

    public long countOwnedBy(UUID owner) {
        return byId.values().stream().filter(f -> f.owner().equals(owner)).count();
    }

    public List<Frame> ownedBy(UUID owner) {
        return byId.values().stream().filter(f -> f.owner().equals(owner)).toList();
    }

    public boolean isMediaUsed(String hash) {
        return byId.values().stream().anyMatch(f -> f.mediaHash().equals(hash));
    }

    /** Frames whose centre is within {@code radius} blocks of {@code point}. */
    public List<Frame> near(String world, Vec3 point, double radius) {
        double r2 = radius * radius;
        List<Frame> result = new ArrayList<>();
        for (Frame frame : inWorld(world)) {
            if (frame.geometry().center().distanceSquared(point) <= r2) {
                result.add(frame);
            }
        }
        return result;
    }

    /** The frame hit first by a ray, or null. {@code maxDistance} usually is the distance to the block hit. */
    public @Nullable Frame raycast(String world, Vec3 origin, Vec3 direction, double maxDistance) {
        Frame best = null;
        double bestT = Double.MAX_VALUE;
        for (Frame frame : inWorld(world)) {
            double t = frame.geometry().raycast(origin, direction, maxDistance);
            if (t >= 0 && t < bestT) {
                bestT = t;
                best = frame;
            }
        }
        return best;
    }
}

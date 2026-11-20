package dev.xcrafttm.xcframe.fabric.state;

import dev.xcrafttm.xcframe.common.geometry.FrameGeometry;
import dev.xcrafttm.xcframe.common.geometry.Vec3;
import dev.xcrafttm.xcframe.common.model.FrameData;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Frames the server sent for the current world. Render thread only. Cleared on disconnect and world change. */
public final class FrameStore {

    /** A frame with its world geometry, computed once. */
    public record Entry(FrameData data, FrameGeometry geometry) {
    }

    private final Map<UUID, Entry> frames = new LinkedHashMap<>();
    private String world = "";

    public static Entry entry(FrameData data) {
        return new Entry(data, new FrameGeometry(data.x(), data.y(), data.z(), data.facing(), data.rotation(),
                data.width(), data.height(), data.offsetU(), data.offsetV()));
    }

    public void replace(String newWorld, List<FrameData> list) {
        frames.clear();
        world = newWorld;
        list.forEach(this::put);
    }

    public void put(FrameData data) {
        if (!data.world().equals(world) && !world.isEmpty()) {
            return;
        }
        frames.put(data.id(), entry(data));
    }

    public void remove(UUID id) {
        frames.remove(id);
    }

    public void clear() {
        frames.clear();
        world = "";
    }

    public @Nullable Entry get(UUID id) {
        return frames.get(id);
    }

    public Collection<Entry> all() {
        return Collections.unmodifiableCollection(frames.values());
    }

    public int size() {
        return frames.size();
    }

    /** First frame hit by a ray within {@code maxDistance}, with its distance. */
    public record Hit(Entry entry, double distance) {
    }

    public @Nullable Hit raycast(Vec3 origin, Vec3 direction, double maxDistance) {
        Hit best = null;
        for (Entry entry : frames.values()) {
            double t = entry.geometry().raycast(origin, direction, maxDistance);
            if (t >= 0 && (best == null || t < best.distance())) {
                best = new Hit(entry, t);
            }
        }
        return best;
    }
}

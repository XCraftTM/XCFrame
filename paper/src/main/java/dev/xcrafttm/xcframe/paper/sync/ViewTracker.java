package dev.xcrafttm.xcframe.paper.sync;

import dev.xcrafttm.xcframe.common.geometry.Vec3;
import dev.xcrafttm.xcframe.paper.frame.Frame;
import dev.xcrafttm.xcframe.paper.frame.FrameManager;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.net.Session;
import dev.xcrafttm.xcframe.paper.net.SessionManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.DoubleSupplier;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

/**
 * Decides which frames each player sees (same world, within view distance) and keeps the clients in step when
 * players move or frames change. Main thread only.
 */
public final class ViewTracker {

    private final FrameManager frames;
    private final MediaLibrary library;
    private final SessionManager sessions;
    private final HdViewer hd;
    private final DoubleSupplier viewDistance;
    private @Nullable FrameViewer fallback;

    public ViewTracker(FrameManager frames, MediaLibrary library, SessionManager sessions, HdViewer hd,
                       DoubleSupplier viewDistance) {
        this.frames = frames;
        this.library = library;
        this.sessions = sessions;
        this.hd = hd;
        this.viewDistance = viewDistance;
    }

    public void fallback(@Nullable FrameViewer viewer) {
        this.fallback = viewer;
    }

    public @Nullable FrameViewer fallback() {
        return fallback;
    }

    public static String worldKey(org.bukkit.World world) {
        return world.getKey().asString();
    }

    private @Nullable FrameViewer viewer(Session session) {
        return switch (session.state()) {
            case PENDING -> null;
            case MODDED -> hd;
            case VANILLA -> fallback;
        };
    }

    private boolean wants(Player player, Frame frame) {
        Location loc = player.getLocation();
        if (!frame.world().equals(worldKey(loc.getWorld())) || library.byHash(frame.mediaHash()) == null) {
            return false;
        }
        double d = viewDistance.getAsDouble();
        return frame.geometry().center().distanceSquared(new Vec3(loc.getX(), loc.getY(), loc.getZ())) <= d * d;
    }

    /** Recomputes what the player should see. Call on join (after the handshake), move, teleport, world change. */
    public void refresh(Player player) {
        Session session = sessions.get(player);
        if (session == null) {
            return;
        }
        FrameViewer viewer = viewer(session);
        if (viewer == null) {
            return;
        }
        String world = worldKey(player.getWorld());
        Map<UUID, Frame> desired = new LinkedHashMap<>();
        for (Frame frame : frames.inWorld(world)) {
            if (wants(player, frame)) {
                desired.put(frame.id(), frame);
            }
        }
        Set<UUID> visible = session.visible();
        if (!world.equals(session.world())) {
            session.world(world);
            visible.clear();
            viewer.sync(player, world, desired.values());
            visible.addAll(desired.keySet());
            return;
        }
        for (UUID id : new ArrayList<>(visible)) {
            if (!desired.containsKey(id)) {
                Frame frame = frames.get(id);
                visible.remove(id);
                if (frame != null) {
                    viewer.hide(player, frame);
                }
            }
        }
        for (Frame frame : desired.values()) {
            if (visible.add(frame.id())) {
                MediaInfo media = library.byHash(frame.mediaHash());
                if (media != null) {
                    viewer.show(player, frame, media);
                }
            }
        }
    }

    /**
     * A frame was added ({@code old == null}), changed, or removed ({@code now == null}). Updates every player who
     * saw it or should see it now.
     */
    public void frameChanged(@Nullable Frame old, @Nullable Frame now) {
        Frame any = now != null ? now : old;
        if (any == null) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            Session session = sessions.get(player);
            FrameViewer viewer = session == null ? null : viewer(session);
            if (viewer == null || !session.world().equals(worldKey(player.getWorld()))) {
                continue;
            }
            boolean was = session.visible().contains(any.id());
            boolean should = now != null && wants(player, now);
            if (was && !should) {
                session.visible().remove(any.id());
                viewer.hide(player, old != null ? old : now);
            } else if (should) {
                MediaInfo media = library.byHash(now.mediaHash());
                if (media == null) {
                    continue;
                }
                if (was) {
                    viewer.update(player, old != null ? old : now, now, media);
                } else {
                    session.visible().add(now.id());
                    viewer.show(player, now, media);
                }
            }
        }
    }

    /** Hides everything from the current viewer and forgets the player's view (before a viewer switch or quit). */
    public void clear(Player player) {
        Session session = sessions.get(player);
        if (session == null) {
            return;
        }
        FrameViewer viewer = viewer(session);
        if (viewer != null) {
            for (UUID id : new HashSet<>(session.visible())) {
                Frame frame = frames.get(id);
                if (frame != null) {
                    viewer.hide(player, frame);
                }
            }
            viewer.reset(player);
        }
        session.visible().clear();
        session.world("");
    }

    /** Re-sends everything to all players (after a reload changed the view distance or fallback settings). */
    public void resyncAll() {
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        for (Player player : players) {
            clear(player);
            refresh(player);
        }
    }
}

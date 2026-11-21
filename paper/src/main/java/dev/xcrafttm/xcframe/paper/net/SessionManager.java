package dev.xcrafttm.xcframe.paper.net;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import dev.xcrafttm.xcframe.common.protocol.Packets;
import dev.xcrafttm.xcframe.common.protocol.packet.HelloPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.WelcomePacket;
import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.config.Limits;
import dev.xcrafttm.xcframe.paper.config.Permissions;
import dev.xcrafttm.xcframe.paper.config.PluginConfig;
import dev.xcrafttm.xcframe.paper.sync.ViewTracker;
import dev.xcrafttm.xcframe.paper.text.Messages;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.jspecify.annotations.Nullable;

/**
 * Tracks every online player's client: waits for the mod's hello after join (configurable timeout), then switches
 * the player to HD or to the map fallback, and refreshes their view when they move between areas or worlds.
 */
public final class SessionManager implements Listener {

    /** Re-check visible frames after moving this far (blocks). */
    private static final double REFRESH_STEP = 4;

    private final XCFramePlugin plugin;
    private final Network network;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, Location> lastRefresh = new HashMap<>();
    private ViewTracker tracker;

    public SessionManager(XCFramePlugin plugin, Network network) {
        this.plugin = plugin;
        this.network = network;
    }

    public void tracker(ViewTracker viewTracker) {
        this.tracker = viewTracker;
    }

    public @Nullable Session get(Player player) {
        return sessions.get(player.getUniqueId());
    }

    /** Sessions are created for players already online when the plugin is (re)loaded. */
    public void startAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            start(player);
        }
    }

    private void start(Player player) {
        Session existing = sessions.get(player.getUniqueId());
        if (existing != null && (existing.modded() || existing.awaitingChannels())) {
            return;
        }
        Session session = new Session(player.getUniqueId());
        sessions.put(player.getUniqueId(), session);
        long ticks = Math.max(1, plugin.config().handshakeTimeoutMs() / 50);
        scheduleVanillaFallback(player, session, ticks, true);
    }

    private void scheduleVanillaFallback(Player player, Session session, long ticks, boolean allowGrace) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (sessions.get(player.getUniqueId()) != session || session.state() != Session.State.PENDING
                    || !player.isOnline()) {
                return;
            }
            // Client already registered XCFrame's channels (so the mod is installed) — wait one more grace window
            // for its hello retry instead of flashing low-quality maps over HD frames.
            if (allowGrace && hasRequiredChannels(player)) {
                scheduleVanillaFallback(player, session, ticks, false);
                return;
            }
            session.state(Session.State.VANILLA);
            refresh(player);
        }, ticks);
    }

    private void refresh(Player player) {
        lastRefresh.put(player.getUniqueId(), player.getLocation());
        tracker.refresh(player);
    }

    public void onHello(Player player, HelloPacket hello) {
        Session session = sessions.computeIfAbsent(player.getUniqueId(), Session::new);
        if (session.modded()) {
            return;
        }
        session.hello(hello.modVersion(), Math.max(256, hello.maxTextureSize()));
        if (!hasRequiredChannels(player)) {
            // Client sent hello before minecraft:register arrived; complete once the channels register.
            session.awaitingChannels(true);
            return;
        }
        completeHello(player, session);
    }

    private boolean hasRequiredChannels(Player player) {
        return network.listens(player, Packets.WELCOME) && network.listens(player, Packets.FRAME_SYNC);
    }

    private void completeHello(Player player, Session session) {
        session.awaitingChannels(false);
        if (session.state() == Session.State.VANILLA) {
            tracker.clear(player); // hello came late: take the map frames away again
        }
        session.state(Session.State.MODDED);
        sendWelcome(player);
        plugin.getLogger().info(player.getName() + " uses the XCFrame mod " + session.modVersion());
        refresh(player);
    }

    /** Sends (or re-sends after /xcf reload) the server limits and clock to a modded player. */
    public void sendWelcome(Player player) {
        PluginConfig config = plugin.config();
        Limits limits = Limits.resolve(player, config.limits());
        String mediaBaseUrl = config.webEnabled() && config.webServeMedia() && plugin.web() != null
                ? config.webPublicUrl() + "/media/" : "";
        network.send(player, new WelcomePacket(System.currentTimeMillis(), config.maxPixelSize(),
                XCFrameConstants.MEDIA_CHUNK_SIZE, XCFrameConstants.UPLOAD_CHUNK_SIZE,
                player.hasPermission(Permissions.UPLOAD), Math.min(limits.maxFileBytes(), config.maxFileBytes()),
                mediaBaseUrl));
    }

    public void resendWelcomeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Session session = get(player);
            if (session != null && session.modded()) {
                sendWelcome(player);
            }
        }
    }

    @EventHandler
    public void onChannelRegister(PlayerRegisterChannelEvent event) {
        Player player = event.getPlayer();
        Session session = get(player);
        if (session != null && session.awaitingChannels() && !session.modded() && hasRequiredChannels(player)) {
            completeHello(player, session);
        }
    }

    public void onMismatch(Player player, int remoteVersion) {
        Session session = get(player);
        if (session == null) {
            return;
        }
        boolean older = remoteVersion < XCFrameConstants.PROTOCOL_VERSION;
        plugin.messages().send(player, older ? "mod.outdated" : "mod.newer",
                Messages.arg("server", XCFrameConstants.PROTOCOL_VERSION), Messages.arg("client", remoteVersion));
        if (session.state() == Session.State.PENDING) {
            session.state(Session.State.VANILLA);
            refresh(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        start(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (tracker.fallback() != null) {
            tracker.fallback().reset(player);
        }
        sessions.remove(player.getUniqueId());
        lastRefresh.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                refresh(player);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                refresh(player);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Session session = get(player);
            if (session == null || !player.isOnline()) {
                return;
            }
            // The client builds a fresh level on respawn: entities and map data are gone, start over.
            if (tracker.fallback() != null && session.state() == Session.State.VANILLA) {
                tracker.fallback().reset(player);
            }
            session.visible().clear();
            session.world("");
            refresh(player);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!event.hasChangedBlock()) {
            return;
        }
        Location last = lastRefresh.get(event.getPlayer().getUniqueId());
        Location to = event.getTo();
        if (last == null || last.getWorld() != to.getWorld() || last.distanceSquared(to) > REFRESH_STEP * REFRESH_STEP) {
            refresh(event.getPlayer());
        }
    }
}

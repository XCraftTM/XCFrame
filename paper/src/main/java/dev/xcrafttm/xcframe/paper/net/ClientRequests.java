package dev.xcrafttm.xcframe.paper.net;

import dev.xcrafttm.xcframe.common.protocol.packet.EditResultPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.FrameEditPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.LibraryListPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.LibraryRequestPacket;
import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.frame.Frame;
import dev.xcrafttm.xcframe.paper.frame.FrameManager;
import dev.xcrafttm.xcframe.paper.frame.FrameService;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.text.Messages;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** The mod's editor requests: frame edits and library listings. */
public final class ClientRequests implements Listener {

    private static final long LIBRARY_COOLDOWN_MS = 200;

    private final XCFramePlugin plugin;
    private final Network network;
    private final SessionManager sessions;
    private final FrameManager frames;
    private final FrameService service;
    private final MediaLibrary library;
    private final Map<UUID, Long> lastLibrary = new HashMap<>();

    public ClientRequests(XCFramePlugin plugin, Network network, SessionManager sessions, FrameManager frames,
                          FrameService service, MediaLibrary library) {
        this.plugin = plugin;
        this.network = network;
        this.sessions = sessions;
        this.frames = frames;
        this.service = service;
        this.library = library;
    }

    private boolean modded(Player player) {
        Session session = sessions.get(player);
        return session != null && session.modded();
    }

    public void library(Player player, LibraryRequestPacket packet) {
        if (!modded(player)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastLibrary.get(player.getUniqueId());
        if (last != null && now - last < LIBRARY_COOLDOWN_MS) {
            return;
        }
        lastLibrary.put(player.getUniqueId(), now);
        List<LibraryListPacket.Entry> entries = library.list(packet.query(), LibraryListPacket.MAX_ENTRIES).stream()
                .map(m -> new LibraryListPacket.Entry(m.hash(), m.name(), m.type(), m.width(), m.height()))
                .toList();
        network.send(player, new LibraryListPacket(entries));
    }

    public void edit(Player player, FrameEditPacket packet) {
        if (!modded(player)) {
            return;
        }
        Frame frame = frames.get(packet.id());
        if (frame == null) {
            reply(player, packet.id(), false, "frame.gone");
            return;
        }
        if (packet.delete()) {
            FrameService.Result result = service.remove(player, frame);
            reply(player, packet.id(), result.ok(), result.key());
            return;
        }
        FrameService.Edit edit = new FrameService.Edit(null, packet.width(), packet.height(), packet.offsetU(),
                packet.offsetV(), packet.rotation(), packet.fitMode(), packet.fullBright(), packet.filter());
        if (packet.media().isBlank()) {
            apply(player, frame, edit);
            return;
        }
        service.withMedia(player, packet.media().trim(),
                (MediaInfo media) -> apply(player, frame, edit.withMedia(media)),
                error -> network.send(player, new EditResultPacket(packet.id(), false,
                        plugin.messages().plain("media.failed", Messages.arg("reason", error)))));
    }

    private void apply(Player player, Frame frame, FrameService.Edit edit) {
        FrameService.Result result = service.edit(player, frame, edit);
        network.send(player, new EditResultPacket(frame.id(), result.ok(),
                plugin.messages().plain(result.key(), Messages.arg("limit", result.detail()),
                        Messages.arg("name", "-"), Messages.arg("size", "-"))));
    }

    private void reply(Player player, UUID id, boolean ok, String key) {
        network.send(player, new EditResultPacket(id, ok, plugin.messages().plain(key,
                Messages.arg("name", "-"), Messages.arg("size", "-"), Messages.arg("limit", "-"))));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastLibrary.remove(event.getPlayer().getUniqueId());
    }
}

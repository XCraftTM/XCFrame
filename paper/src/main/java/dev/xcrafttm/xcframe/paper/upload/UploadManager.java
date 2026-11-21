package dev.xcrafttm.xcframe.paper.upload;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import dev.xcrafttm.xcframe.common.media.ChunkAssembler;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadBeginPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadChunkPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadEndPacket;
import dev.xcrafttm.xcframe.common.protocol.packet.UploadResultPacket;
import dev.xcrafttm.xcframe.paper.XCFramePlugin;
import dev.xcrafttm.xcframe.paper.config.Limits;
import dev.xcrafttm.xcframe.paper.config.Permissions;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import dev.xcrafttm.xcframe.paper.net.Network;
import dev.xcrafttm.xcframe.paper.net.Session;
import dev.xcrafttm.xcframe.paper.net.SessionManager;
import dev.xcrafttm.xcframe.paper.text.Messages;
import java.util.HashMap;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** Chunked uploads from the mod's upload screen. One upload per player at a time. */
public final class UploadManager implements Listener {

    private record Upload(int id, String fileName, ChunkAssembler assembler) {
    }

    private final XCFramePlugin plugin;
    private final Network network;
    private final SessionManager sessions;
    private final MediaLibrary library;
    private final Map<UUID, Upload> uploads = new HashMap<>();

    public UploadManager(XCFramePlugin plugin, Network network, SessionManager sessions, MediaLibrary library) {
        this.plugin = plugin;
        this.network = network;
        this.sessions = sessions;
        this.library = library;
    }

    private void fail(Player player, int id, String key, TagResolver... args) {
        network.send(player, new UploadResultPacket(id, false, plugin.messages().plain(key, args), "", ""));
    }

    public void begin(Player player, UploadBeginPacket packet) {
        Session session = sessions.get(player);
        if (session == null || !session.modded()) {
            return;
        }
        if (!player.hasPermission(Permissions.UPLOAD)) {
            fail(player, packet.uploadId(), "no-permission");
            return;
        }
        long max = Math.min(plugin.config().maxFileBytes(),
                Limits.resolve(player, plugin.config().limits()).maxFileBytes());
        if (packet.totalSize() <= 0 || packet.totalSize() > max) {
            fail(player, packet.uploadId(), "upload.too-big", Messages.arg("max", max / 1024 / 1024));
            return;
        }
        if (!session.tryUpload(plugin.config().uploadsPerMinute())) {
            fail(player, packet.uploadId(), "upload.rate-limit");
            return;
        }
        int chunks = ChunkAssembler.chunkCount(packet.totalSize(), XCFrameConstants.UPLOAD_CHUNK_SIZE);
        uploads.put(player.getUniqueId(), new Upload(packet.uploadId(), packet.fileName(),
                new ChunkAssembler(packet.sha256(), chunks, packet.totalSize(), max)));
    }

    public void chunk(Player player, UploadChunkPacket packet) {
        Upload upload = uploads.get(player.getUniqueId());
        if (upload == null || upload.id() != packet.uploadId()) {
            return;
        }
        try {
            upload.assembler().accept(packet.index(), packet.data());
        } catch (IllegalArgumentException e) {
            uploads.remove(player.getUniqueId());
            fail(player, upload.id(), "upload.broken");
        }
    }

    public void end(Player player, UploadEndPacket packet) {
        Upload upload = uploads.remove(player.getUniqueId());
        if (upload == null || upload.id() != packet.uploadId()) {
            return;
        }
        if (!upload.assembler().isComplete()) {
            fail(player, upload.id(), "upload.broken");
            return;
        }
        UUID playerId = player.getUniqueId();
        String playerName = player.getName();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            byte[] data;
            try {
                data = upload.assembler().assemble();
            } catch (IllegalArgumentException | IllegalStateException e) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) {
                        fail(player, upload.id(), "upload.broken");
                    }
                });
                return;
            }
            library.importBytes(data, upload.fileName(), playerId, playerName)
                    .whenComplete((media, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!player.isOnline()) {
                            return;
                        }
                        if (error != null) {
                            Throwable cause = error.getCause() != null ? error.getCause() : error;
                            String reason = cause.getMessage() == null ? "Unknown error" : cause.getMessage();
                            network.send(player, new UploadResultPacket(upload.id(), false,
                                    plugin.messages().plain("upload.failed", Messages.arg("reason", reason)),
                                    "", ""));
                        } else {
                            done(player, upload.id(), media);
                        }
                    }));
        });
    }

    private void done(Player player, int id, MediaInfo media) {
        network.send(player, new UploadResultPacket(id, true,
                plugin.messages().plain("upload.done", Messages.arg("name", media.name())), media.hash(),
                media.name()));
        player.sendMessage(plugin.messages().component("upload.done-chat", Messages.arg("name", media.name()))
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.suggestCommand("/xcf place " + media.name())));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        uploads.remove(event.getPlayer().getUniqueId());
    }
}

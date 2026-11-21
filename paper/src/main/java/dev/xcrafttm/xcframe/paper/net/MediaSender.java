package dev.xcrafttm.xcframe.paper.net;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import dev.xcrafttm.xcframe.common.media.ChunkAssembler;
import dev.xcrafttm.xcframe.common.protocol.packet.MediaChunkPacket;
import dev.xcrafttm.xcframe.paper.media.MediaInfo;
import dev.xcrafttm.xcframe.paper.media.MediaLibrary;
import java.io.IOException;
import java.util.Arrays;
import java.util.function.IntSupplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Sends media files to modded clients in {@link XCFrameConstants#MEDIA_CHUNK_SIZE} pieces, limited per player to
 * the configured KiB/s so a big GIF never stalls the connection. Runs every tick on the main thread; files are read
 * from disk asynchronously.
 */
public final class MediaSender {

    /** Caps concurrent queued media reads per player so a client cannot fill server memory with requests. */
    private static final int MAX_IN_FLIGHT = 16;

    /** One file being sent to one player. */
    static final class Transfer {
        final String hash;
        final byte[] data;
        final int total;
        int next;

        Transfer(String hash, byte[] data) {
            this.hash = hash;
            this.data = data;
            this.total = ChunkAssembler.chunkCount(data.length, XCFrameConstants.MEDIA_CHUNK_SIZE);
        }
    }

    private final Plugin plugin;
    private final Network network;
    private final SessionManager sessions;
    private final MediaLibrary library;
    private final IntSupplier rateKib;

    public MediaSender(Plugin plugin, Network network, SessionManager sessions, MediaLibrary library,
                       IntSupplier rateKib) {
        this.plugin = plugin;
        this.network = network;
        this.sessions = sessions;
        this.library = library;
        this.rateKib = rateKib;
    }

    public void request(Player player, String hash) {
        Session session = sessions.get(player);
        if (session == null || !session.modded() || session.mediaInFlight.size() >= MAX_IN_FLIGHT
                || !session.mediaInFlight.add(hash)) {
            return;
        }
        MediaInfo info = library.byHash(hash);
        if (info == null) {
            session.mediaInFlight.remove(hash);
            network.send(player, MediaChunkPacket.missing(hash));
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            byte[] data;
            try {
                data = library.read(info);
            } catch (IOException e) {
                data = null;
                plugin.getLogger().warning("Media file " + info.fileName() + " is missing: " + e.getMessage());
            }
            byte[] result = data;
            Bukkit.getScheduler().runTask(plugin, () -> {
                Session current = sessions.get(player);
                if (current != session || !player.isOnline()) {
                    return;
                }
                if (result == null) {
                    session.mediaInFlight.remove(hash);
                    network.send(player, MediaChunkPacket.missing(hash));
                } else {
                    session.transfers.addLast(new Transfer(hash, result));
                }
            });
        });
    }

    /** Called every tick. */
    public void tick() {
        double perTick = rateKib.getAsInt() * 1024.0 / 20.0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            Session session = sessions.get(player);
            if (session == null || session.transfers.isEmpty()) {
                continue;
            }
            // Allow up to one second of saved-up budget so a pause does not cause a burst.
            session.sendBudget = Math.min(session.sendBudget + perTick, Math.max(perTick * 20,
                    XCFrameConstants.MEDIA_CHUNK_SIZE));
            while (!session.transfers.isEmpty() && session.sendBudget >= Math.min(
                    XCFrameConstants.MEDIA_CHUNK_SIZE, perTick * 20)) {
                Transfer t = session.transfers.peekFirst();
                int from = t.next * XCFrameConstants.MEDIA_CHUNK_SIZE;
                int to = Math.min(t.data.length, from + XCFrameConstants.MEDIA_CHUNK_SIZE);
                byte[] piece = Arrays.copyOfRange(t.data, from, to);
                network.send(player, new MediaChunkPacket(t.hash, t.next, t.total, t.data.length, piece));
                session.sendBudget -= piece.length;
                t.next++;
                if (t.next >= t.total) {
                    session.transfers.pollFirst();
                    session.mediaInFlight.remove(t.hash);
                }
            }
        }
    }
}

package dev.xcrafttm.xcframe.paper.net;

import dev.xcrafttm.xcframe.common.protocol.Direction;
import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.Packets;
import dev.xcrafttm.xcframe.common.protocol.ProtocolException;
import dev.xcrafttm.xcframe.common.protocol.ProtocolMismatchException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.Messenger;

/**
 * Plugin channels. Incoming payloads are decoded with the shared codecs and handed to the registered handler on the
 * main thread (Bukkit delivers plugin messages there).
 */
public final class Network {

    /** Called when a client speaks another protocol version. */
    public interface MismatchHandler {
        void onMismatch(Player player, int remoteVersion);
    }

    private final Plugin plugin;
    private final Logger logger;
    private final Map<PacketType<?>, BiConsumer<Player, Packet>> handlers = new HashMap<>();
    private MismatchHandler mismatchHandler = (player, version) -> { };

    public Network(Plugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
    }

    @SuppressWarnings("unchecked")
    public <T extends Packet> void on(PacketType<T> type, BiConsumer<Player, T> handler) {
        handlers.put(type, (player, packet) -> handler.accept(player, (T) packet));
    }

    public void onMismatch(MismatchHandler handler) {
        this.mismatchHandler = handler;
    }

    public void register() {
        Messenger messenger = plugin.getServer().getMessenger();
        for (PacketType<?> type : Packets.of(Direction.TO_CLIENT)) {
            messenger.registerOutgoingPluginChannel(plugin, type.channel());
        }
        for (PacketType<?> type : Packets.of(Direction.TO_SERVER)) {
            messenger.registerIncomingPluginChannel(plugin, type.channel(),
                    (channel, player, message) -> receive(type, player, message));
        }
    }

    public void unregister() {
        Messenger messenger = plugin.getServer().getMessenger();
        messenger.unregisterIncomingPluginChannel(plugin);
        messenger.unregisterOutgoingPluginChannel(plugin);
    }

    private void receive(PacketType<?> type, Player player, byte[] message) {
        BiConsumer<Player, Packet> handler = handlers.get(type);
        if (handler == null) {
            return;
        }
        Packet packet;
        try {
            packet = Packets.decode(type, message);
        } catch (ProtocolMismatchException e) {
            mismatchHandler.onMismatch(player, e.remoteVersion());
            return;
        } catch (ProtocolException | IllegalArgumentException e) {
            logger.warning("Bad " + type.name() + " packet from " + player.getName() + ": " + e.getMessage());
            return;
        }
        handler.accept(player, packet);
    }

    /** Sends a packet if the plugin is enabled and the client listens on its channel. */
    public boolean send(Player player, Packet packet) {
        if (!plugin.isEnabled()) {
            return false;
        }
        if (!listens(player, packet.type())) {
            logger.warning("Skipping " + packet.type().channel() + " to " + player.getName()
                    + ": client has not registered this channel");
            return false;
        }
        player.sendPluginMessage(plugin, packet.type().channel(), Packets.encode(packet));
        return true;
    }

    public boolean listens(Player player, PacketType<?> type) {
        return player.getListeningPluginChannels().contains(type.channel());
    }
}

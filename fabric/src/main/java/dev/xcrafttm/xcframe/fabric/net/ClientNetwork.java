package dev.xcrafttm.xcframe.fabric.net;

import dev.xcrafttm.xcframe.common.protocol.Direction;
import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.Packets;
import dev.xcrafttm.xcframe.common.protocol.ProtocolException;
import dev.xcrafttm.xcframe.common.protocol.ProtocolMismatchException;
import dev.xcrafttm.xcframe.fabric.XCFrameClient;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Registers the XCFrame channels with Fabric and routes decoded packets to handlers (render thread). */
public final class ClientNetwork {

    private final Map<PacketType<?>, Consumer<Packet>> handlers = new HashMap<>();
    private IntConsumer mismatchHandler = version -> { };
    /** Packet types already logged once per game session, for support logs. */
    private final java.util.Set<PacketType<?>> seen = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @SuppressWarnings("unchecked")
    public <T extends Packet> void on(PacketType<T> type, Consumer<T> handler) {
        handlers.put(type, packet -> handler.accept((T) packet));
    }

    public void onMismatch(IntConsumer handler) {
        this.mismatchHandler = handler;
    }

    public void register() {
        for (PacketType<?> packetType : Packets.ALL) {
            CustomPacketPayload.Type<XCPayload> type = XCPayload.type(packetType);
            if (packetType.direction() == Direction.TO_CLIENT) {
                PayloadTypeRegistry.clientboundPlay().register(type, XCPayload.codec(type, packetType.maxPayload()));
                if (!ClientPlayNetworking.registerGlobalReceiver(type,
                        (payload, context) -> receive(packetType, payload))) {
                    XCFrameClient.LOGGER.error("Could not register receiver for {}", type.id());
                }
            } else {
                PayloadTypeRegistry.serverboundPlay().register(type, XCPayload.codec(type, packetType.maxPayload()));
            }
        }
    }

    private void receive(PacketType<?> type, XCPayload payload) {
        if (seen.add(type)) {
            XCFrameClient.LOGGER.info("First {} packet from the server ({} bytes)", type.name(), payload.data().length);
        }
        Consumer<Packet> handler = handlers.get(type);
        if (handler == null) {
            return;
        }
        Packet packet;
        try {
            packet = Packets.decode(type, payload.data());
        } catch (ProtocolMismatchException e) {
            mismatchHandler.accept(e.remoteVersion());
            return;
        } catch (ProtocolException | IllegalArgumentException e) {
            XCFrameClient.LOGGER.warn("Bad {} packet from the server: {}", type.name(), e.getMessage());
            return;
        }
        handler.accept(packet);
    }

    public boolean canSend(PacketType<?> type) {
        return ClientPlayNetworking.canSend(XCPayload.type(type));
    }

    public void send(Packet packet) {
        if (canSend(packet.type())) {
            ClientPlayNetworking.send(new XCPayload(XCPayload.type(packet.type()), Packets.encode(packet)));
        }
    }
}

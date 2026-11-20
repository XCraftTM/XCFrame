package dev.xcrafttm.xcframe.fabric.net;

import dev.xcrafttm.xcframe.common.protocol.PacketType;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * One XCFrame channel as a vanilla custom payload: the bytes are the shared wire format
 * ({@code [protocol version][body]}), decoded by {@code common} so client and server use the same codecs.
 */
public record XCPayload(CustomPacketPayload.Type<XCPayload> type, byte[] data) implements CustomPacketPayload {

    private static final Map<String, CustomPacketPayload.Type<XCPayload>> TYPES = new HashMap<>();

    public static CustomPacketPayload.Type<XCPayload> type(PacketType<?> packetType) {
        return TYPES.computeIfAbsent(packetType.channel(),
                channel -> new CustomPacketPayload.Type<>(Identifier.parse(channel)));
    }

    public static StreamCodec<FriendlyByteBuf, XCPayload> codec(CustomPacketPayload.Type<XCPayload> type,
                                                                int maxBytes) {
        return StreamCodec.of(
                (buf, payload) -> buf.writeBytes(payload.data()),
                buf -> {
                    int length = buf.readableBytes();
                    if (length > maxBytes) {
                        throw new IllegalArgumentException("Payload too large: " + length);
                    }
                    byte[] data = new byte[length];
                    buf.readBytes(data);
                    return new XCPayload(type, data);
                });
    }
}

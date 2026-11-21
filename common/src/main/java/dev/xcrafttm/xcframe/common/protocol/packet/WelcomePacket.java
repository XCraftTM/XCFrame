package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/**
 * Server to client: handshake answer with limits, the server clock (epoch millis) for GIF sync, and an optional
 * HTTP base URL for direct media downloads (empty when disabled).
 */
public record WelcomePacket(long serverTime, int maxPixelSize, int mediaChunkSize, int uploadChunkSize,
                            boolean uploadsAllowed, long maxUploadBytes, String mediaBaseUrl) implements Packet {

    public static WelcomePacket read(PacketReader in) {
        return new WelcomePacket(in.readLong(), in.readVarInt(), in.readVarInt(), in.readVarInt(), in.readBoolean(),
                in.readLong(), in.readString(512));
    }

    @Override
    public void write(PacketWriter out) {
        out.writeLong(serverTime).writeVarInt(maxPixelSize).writeVarInt(mediaChunkSize).writeVarInt(uploadChunkSize)
                .writeBoolean(uploadsAllowed).writeLong(maxUploadBytes).writeString(mediaBaseUrl);
    }

    @Override
    public PacketType<?> type() {
        return Packets.WELCOME;
    }
}

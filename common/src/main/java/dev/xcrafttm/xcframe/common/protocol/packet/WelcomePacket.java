package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Server to client: handshake answer with limits and the server clock (epoch millis) for GIF sync. */
public record WelcomePacket(long serverTime, int maxPixelSize, int mediaChunkSize, int uploadChunkSize, boolean uploadsAllowed, long maxUploadBytes) implements Packet {

    public static WelcomePacket read(PacketReader in) {
        return new WelcomePacket(in.readLong(), in.readVarInt(), in.readVarInt(), in.readVarInt(), in.readBoolean(), in.readLong());
    }

    @Override
    public void write(PacketWriter out) {
        out.writeLong(serverTime).writeVarInt(maxPixelSize).writeVarInt(mediaChunkSize).writeVarInt(uploadChunkSize).writeBoolean(uploadsAllowed).writeLong(maxUploadBytes);
    }

    @Override
    public PacketType<?> type() {
        return Packets.WELCOME;
    }
}

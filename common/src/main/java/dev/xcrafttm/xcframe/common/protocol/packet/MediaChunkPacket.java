package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Server to client: one piece of a media file. {@code total == 0} means the server does not have it. */
public record MediaChunkPacket(String hash, int index, int total, long totalSize, byte[] data) implements Packet {

    /** Tells the client the server does not have this media. */
    public static MediaChunkPacket missing(String hash) {
        return new MediaChunkPacket(hash, 0, 0, 0, new byte[0]);
    }

    public static MediaChunkPacket read(PacketReader in) {
        return new MediaChunkPacket(Hashes.readHash(in), in.readVarInt(), in.readVarInt(), in.readLong(), in.readBytes(XCFrameConstants.MAX_CLIENTBOUND_PAYLOAD));
    }

    @Override
    public void write(PacketWriter out) {
        out.writeString(hash).writeVarInt(index).writeVarInt(total).writeLong(totalSize).writeBytes(data);
    }

    @Override
    public PacketType<?> type() {
        return Packets.MEDIA_CHUNK;
    }
}

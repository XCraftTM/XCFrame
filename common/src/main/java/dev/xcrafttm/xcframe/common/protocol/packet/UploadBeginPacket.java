package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Client to server: an upload starts. {@code sha256} is the hash of the raw file the client sends. */
public record UploadBeginPacket(int uploadId, String fileName, long totalSize, String sha256) implements Packet {

    public static UploadBeginPacket read(PacketReader in) {
        return new UploadBeginPacket(in.readVarInt(), in.readString(256), in.readLong(), Hashes.readHash(in));
    }

    @Override
    public void write(PacketWriter out) {
        out.writeVarInt(uploadId).writeString(fileName).writeLong(totalSize).writeString(sha256);
    }

    @Override
    public PacketType<?> type() {
        return Packets.UPLOAD_BEGIN;
    }
}

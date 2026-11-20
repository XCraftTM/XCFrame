package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Server to client: outcome of an upload. On success {@code hash} and {@code name} identify the library entry. */
public record UploadResultPacket(int uploadId, boolean ok, String message, String hash, String name) implements Packet {

    public static UploadResultPacket read(PacketReader in) {
        return new UploadResultPacket(in.readVarInt(), in.readBoolean(), in.readString(1024), Hashes.readOptionalHash(in), in.readString(64));
    }

    @Override
    public void write(PacketWriter out) {
        out.writeVarInt(uploadId).writeBoolean(ok).writeString(message).writeString(hash).writeString(name);
    }

    @Override
    public PacketType<?> type() {
        return Packets.UPLOAD_RESULT;
    }
}

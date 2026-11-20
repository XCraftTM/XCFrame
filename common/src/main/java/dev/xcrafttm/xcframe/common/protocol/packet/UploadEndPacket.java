package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Client to server: all chunks are sent, import the file. */
public record UploadEndPacket(int uploadId) implements Packet {

    public static UploadEndPacket read(PacketReader in) {
        return new UploadEndPacket(in.readVarInt());
    }

    @Override
    public void write(PacketWriter out) {
        out.writeVarInt(uploadId);
    }

    @Override
    public PacketType<?> type() {
        return Packets.UPLOAD_END;
    }
}

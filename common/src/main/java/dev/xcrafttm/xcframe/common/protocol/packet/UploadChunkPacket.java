package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Client to server: one piece of an upload, in order. */
public record UploadChunkPacket(int uploadId, int index, byte[] data) implements Packet {

    public static UploadChunkPacket read(PacketReader in) {
        return new UploadChunkPacket(in.readVarInt(), in.readVarInt(), in.readBytes(XCFrameConstants.UPLOAD_CHUNK_SIZE));
    }

    @Override
    public void write(PacketWriter out) {
        out.writeVarInt(uploadId).writeVarInt(index).writeBytes(data);
    }

    @Override
    public PacketType<?> type() {
        return Packets.UPLOAD_CHUNK;
    }
}

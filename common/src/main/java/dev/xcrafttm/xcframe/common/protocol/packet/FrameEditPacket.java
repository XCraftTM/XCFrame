package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.model.FitMode;
import dev.xcrafttm.xcframe.common.model.TextureFilter;
import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;
import java.util.UUID;

/**
 * Client to server: the editor's "Apply" or "Delete". Carries the full desired state; the server checks every field
 * again. {@code media} is a library name, hash or URL; empty means unchanged. Moves along the wall are expressed
 * through the offsets (whole and fractional blocks).
 */
public record FrameEditPacket(UUID id, boolean delete, String media, float width, float height, float offsetU,
                              float offsetV, int rotation, FitMode fitMode, boolean fullBright,
                              TextureFilter filter) implements Packet {

    public static FrameEditPacket delete(UUID id) {
        return new FrameEditPacket(id, true, "", 1, 1, 0, 0, 0, FitMode.STRETCH, false, TextureFilter.AUTO);
    }

    public static FrameEditPacket read(PacketReader in) {
        FrameEditPacket packet = new FrameEditPacket(in.readUuid(), in.readBoolean(), in.readString(2048),
                in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readByte() & 3,
                FitMode.byId(in.readByte()), in.readBoolean(), TextureFilter.byId(in.readByte()));
        FrameCodec.checkSize(packet.width);
        FrameCodec.checkSize(packet.height);
        FrameCodec.checkOffset(packet.offsetU);
        FrameCodec.checkOffset(packet.offsetV);
        return packet;
    }

    @Override
    public void write(PacketWriter out) {
        out.writeUuid(id).writeBoolean(delete).writeString(media)
                .writeFloat(width).writeFloat(height).writeFloat(offsetU).writeFloat(offsetV)
                .writeByte(rotation).writeByte(fitMode.ordinal()).writeBoolean(fullBright)
                .writeByte(filter.ordinal());
    }

    @Override
    public PacketType<?> type() {
        return Packets.FRAME_EDIT;
    }
}

package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.model.FrameData;
import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Server to client: a known frame changed (media, size, position, ...). */
public record FrameUpdatePacket(FrameData frame) implements Packet {

    public static FrameUpdatePacket read(PacketReader in) {
        return new FrameUpdatePacket(FrameCodec.read(in));
    }

    @Override
    public void write(PacketWriter out) {
        FrameCodec.write(out, frame);
    }

    @Override
    public PacketType<?> type() {
        return Packets.FRAME_UPDATE;
    }
}

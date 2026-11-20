package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.model.FrameData;
import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Server to client: a frame came into view or was placed. */
public record FrameAddPacket(FrameData frame) implements Packet {

    public static FrameAddPacket read(PacketReader in) {
        return new FrameAddPacket(FrameCodec.read(in));
    }

    @Override
    public void write(PacketWriter out) {
        FrameCodec.write(out, frame);
    }

    @Override
    public PacketType<?> type() {
        return Packets.FRAME_ADD;
    }
}

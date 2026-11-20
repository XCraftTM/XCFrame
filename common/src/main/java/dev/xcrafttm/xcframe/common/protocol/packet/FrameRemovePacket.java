package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;
import java.util.UUID;

/** Server to client: forget a frame. */
public record FrameRemovePacket(UUID id) implements Packet {

    public static FrameRemovePacket read(PacketReader in) {
        return new FrameRemovePacket(in.readUuid());
    }

    @Override
    public void write(PacketWriter out) {
        out.writeUuid(id);
    }

    @Override
    public PacketType<?> type() {
        return Packets.FRAME_REMOVE;
    }
}

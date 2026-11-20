package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;
import java.util.UUID;

/** Server to client: outcome of a frame edit. */
public record EditResultPacket(UUID id, boolean ok, String message) implements Packet {

    public static EditResultPacket read(PacketReader in) {
        return new EditResultPacket(in.readUuid(), in.readBoolean(), in.readString(1024));
    }

    @Override
    public void write(PacketWriter out) {
        out.writeUuid(id).writeBoolean(ok).writeString(message);
    }

    @Override
    public PacketType<?> type() {
        return Packets.EDIT_RESULT;
    }
}

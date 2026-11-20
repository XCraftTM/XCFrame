package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Client to server: the client has the mod. The protocol version travels in the header. */
public record HelloPacket(String modVersion, int maxTextureSize) implements Packet {

    public static HelloPacket read(PacketReader in) {
        return new HelloPacket(in.readString(64), in.readVarInt());
    }

    @Override
    public void write(PacketWriter out) {
        out.writeString(modVersion).writeVarInt(maxTextureSize);
    }

    @Override
    public PacketType<?> type() {
        return Packets.HELLO;
    }
}

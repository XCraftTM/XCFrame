package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Client to server: list library entries whose name contains {@code query} (empty = newest). */
public record LibraryRequestPacket(String query) implements Packet {

    public static LibraryRequestPacket read(PacketReader in) {
        return new LibraryRequestPacket(in.readString(64));
    }

    @Override
    public void write(PacketWriter out) {
        out.writeString(query);
    }

    @Override
    public PacketType<?> type() {
        return Packets.LIBRARY_REQUEST;
    }
}

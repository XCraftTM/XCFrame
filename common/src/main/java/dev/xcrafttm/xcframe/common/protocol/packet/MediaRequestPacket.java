package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.Packet;
import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.PacketType;
import dev.xcrafttm.xcframe.common.protocol.PacketWriter;
import dev.xcrafttm.xcframe.common.protocol.Packets;

/** Client to server: send this media, it is not in the client cache. */
public record MediaRequestPacket(String hash) implements Packet {

    public static MediaRequestPacket read(PacketReader in) {
        return new MediaRequestPacket(Hashes.readHash(in));
    }

    @Override
    public void write(PacketWriter out) {
        out.writeString(hash);
    }

    @Override
    public PacketType<?> type() {
        return Packets.MEDIA_REQUEST;
    }
}

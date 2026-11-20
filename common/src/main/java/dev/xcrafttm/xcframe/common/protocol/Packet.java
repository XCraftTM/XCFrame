package dev.xcrafttm.xcframe.common.protocol;

/** A packet body. The protocol version header is added by {@link Packets}. */
public interface Packet {

    void write(PacketWriter out);

    PacketType<?> type();
}

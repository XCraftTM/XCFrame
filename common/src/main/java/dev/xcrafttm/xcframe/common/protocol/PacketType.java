package dev.xcrafttm.xcframe.common.protocol;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import java.util.function.Function;

/**
 * One plugin channel. {@code name} is the path part, the channel is {@code xcframe:<name>}.
 */
public record PacketType<T extends Packet>(String name, Direction direction, Class<T> packetClass,
                                           Function<PacketReader, T> reader) {

    public String channel() {
        return XCFrameConstants.channel(name);
    }

    public int maxPayload() {
        return direction == Direction.TO_CLIENT
                ? XCFrameConstants.MAX_CLIENTBOUND_PAYLOAD
                : XCFrameConstants.MAX_SERVERBOUND_PAYLOAD;
    }
}

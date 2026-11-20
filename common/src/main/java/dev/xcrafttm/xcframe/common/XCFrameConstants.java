package dev.xcrafttm.xcframe.common;

/**
 * Values both sides must agree on. Plain Java only: this module never sees Minecraft classes.
 */
public final class XCFrameConstants {

    /** Mod id, plugin-channel namespace and permission prefix. */
    public static final String NAMESPACE = "xcframe";

    /** Display name used in logs. */
    public static final String NAME = "XCFrame";

    /**
     * Wire protocol version. Bump on every incompatible packet change so an outdated client gets a clear
     * "please update" message instead of a decode error.
     */
    public static final int PROTOCOL_VERSION = 1;

    /**
     * Vanilla 26.3 limits (verified in the decompiled 26.3 sources): ClientboundCustomPayloadPacket allows
     * 1 048 576 bytes, ServerboundCustomPayloadPacket allows 32 767 bytes.
     */
    public static final int MAX_CLIENTBOUND_PAYLOAD = 1_048_576;
    public static final int MAX_SERVERBOUND_PAYLOAD = 32_767;

    /** Media bytes per {@code media_chunk}. Far below the clientbound limit so rate limiting stays smooth. */
    public static final int MEDIA_CHUNK_SIZE = 64 * 1024;

    /** File bytes per {@code upload_chunk}, leaving room for the header under the serverbound limit. */
    public static final int UPLOAD_CHUNK_SIZE = 24 * 1024;

    /** Gap between a frame quad and its wall, in blocks, against z-fighting. */
    public static final double WALL_OFFSET = 0.005;

    private XCFrameConstants() {
    }

    /** Full channel id for a packet name, e.g. {@code channel("hello")} = {@code "xcframe:hello"}. */
    public static String channel(String packetName) {
        return NAMESPACE + ":" + packetName;
    }
}

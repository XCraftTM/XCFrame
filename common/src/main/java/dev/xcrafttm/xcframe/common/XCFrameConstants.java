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

    private XCFrameConstants() {
    }

    /** Full channel id for a packet name, e.g. {@code channel("hello")} = {@code "xcframe:hello"}. */
    public static String channel(String packetName) {
        return NAMESPACE + ":" + packetName;
    }
}

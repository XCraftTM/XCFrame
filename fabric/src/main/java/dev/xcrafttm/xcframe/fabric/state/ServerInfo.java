package dev.xcrafttm.xcframe.fabric.state;

import dev.xcrafttm.xcframe.common.protocol.packet.WelcomePacket;
import org.jspecify.annotations.Nullable;

/** What the server told us in {@code welcome}, plus the clock offset for GIF sync. */
public final class ServerInfo {

    private @Nullable WelcomePacket welcome;
    private long clockOffsetMs;
    private boolean helloSent;

    public void welcome(WelcomePacket packet) {
        this.welcome = packet;
        this.clockOffsetMs = packet.serverTime() - System.currentTimeMillis();
    }

    public @Nullable WelcomePacket welcome() {
        return welcome;
    }

    /** True once the server answered our hello: XCFrame is active on this connection. */
    public boolean active() {
        return welcome != null;
    }

    /** The server's clock, in epoch millis. */
    public long serverTimeMs() {
        return System.currentTimeMillis() + clockOffsetMs;
    }

    public boolean helloSent() {
        return helloSent;
    }

    public void helloSent(boolean value) {
        this.helloSent = value;
    }

    public void reset() {
        welcome = null;
        clockOffsetMs = 0;
        helloSent = false;
    }
}

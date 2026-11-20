package dev.xcrafttm.xcframe.common.protocol;

/** The other side speaks a different protocol version. */
public final class ProtocolMismatchException extends ProtocolException {

    private final int remoteVersion;

    public ProtocolMismatchException(int remoteVersion, int localVersion) {
        super("Protocol " + remoteVersion + " does not match " + localVersion);
        this.remoteVersion = remoteVersion;
    }

    public int remoteVersion() {
        return remoteVersion;
    }
}

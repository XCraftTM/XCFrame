package dev.xcrafttm.xcframe.common.protocol.packet;

import dev.xcrafttm.xcframe.common.protocol.PacketReader;
import dev.xcrafttm.xcframe.common.protocol.ProtocolException;

/** SHA-256 hex strings on the wire. */
public final class Hashes {

    private Hashes() {
    }

    public static boolean isValid(String hash) {
        if (hash.length() != 64) {
            return false;
        }
        for (int i = 0; i < hash.length(); i++) {
            char c = hash.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
                return false;
            }
        }
        return true;
    }

    static String readHash(PacketReader in) {
        String hash = in.readString(64);
        if (!isValid(hash)) {
            throw new ProtocolException("Bad media hash");
        }
        return hash;
    }

    /** Reads a hash or the empty string. */
    static String readOptionalHash(PacketReader in) {
        String hash = in.readString(64);
        if (!hash.isEmpty() && !isValid(hash)) {
            throw new ProtocolException("Bad media hash");
        }
        return hash;
    }
}

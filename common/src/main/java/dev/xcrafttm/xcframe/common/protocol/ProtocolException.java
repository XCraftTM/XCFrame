package dev.xcrafttm.xcframe.common.protocol;

/** A packet could not be decoded. */
public class ProtocolException extends RuntimeException {

    public ProtocolException(String message) {
        super(message);
    }
}

package dev.xcrafttm.xcframe.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class XCFrameConstantsTest {

    @Test
    void channelUsesNamespace() {
        assertEquals("xcframe:hello", XCFrameConstants.channel("hello"));
    }
}

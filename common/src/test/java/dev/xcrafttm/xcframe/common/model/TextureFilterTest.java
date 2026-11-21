package dev.xcrafttm.xcframe.common.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TextureFilterTest {

    @Test
    void autoIsSharpForSmallImagesOnly() {
        assertTrue(TextureFilter.AUTO.sharp(16, 16));
        assertTrue(TextureFilter.AUTO.sharp(256, 128));
        assertFalse(TextureFilter.AUTO.sharp(1920, 1080));
    }

    @Test
    void fixedModesIgnoreTheSize() {
        assertTrue(TextureFilter.SHARP.sharp(4096, 4096));
        assertFalse(TextureFilter.SMOOTH.sharp(16, 16));
    }

    @Test
    void parsesCommandNames() {
        assertEquals(TextureFilter.SHARP, TextureFilter.parse("sharp"));
        assertEquals(TextureFilter.SMOOTH, TextureFilter.byId(1));
    }
}

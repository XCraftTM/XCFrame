package dev.xcrafttm.xcframe.common.model;

import java.util.Locale;

/** How a frame's image is magnified when seen up close (set per frame in the editor). */
public enum TextureFilter {
    /** Sharp pixels for small images (pixel art, block textures), smooth for larger pictures. */
    AUTO,
    /** Smooth: neighbouring pixels are blended. Best for photos. */
    SMOOTH,
    /** Sharp square pixels like Minecraft's own textures. Best for pixel art. */
    SHARP;

    /** In AUTO mode, images whose longer side is at most this many pixels are drawn sharp. */
    public static final int AUTO_SHARP_MAX_PIXELS = 256;

    public static TextureFilter byId(int id) {
        TextureFilter[] values = values();
        if (id < 0 || id >= values.length) {
            throw new IllegalArgumentException("Bad texture filter id " + id);
        }
        return values[id];
    }

    public static TextureFilter parse(String name) {
        return valueOf(name.toUpperCase(Locale.ROOT));
    }

    /** Whether an image of this pixel size is drawn with sharp pixels. */
    public boolean sharp(int imageWidth, int imageHeight) {
        return switch (this) {
            case SHARP -> true;
            case SMOOTH -> false;
            case AUTO -> Math.max(imageWidth, imageHeight) <= AUTO_SHARP_MAX_PIXELS;
        };
    }
}

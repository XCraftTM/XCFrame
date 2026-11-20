package dev.xcrafttm.xcframe.common.model;

/** Kind of media file stored in the library. */
public enum MediaType {
    PNG("png", false),
    JPEG("jpg", false),
    GIF("gif", true);

    private final String extension;
    private final boolean animated;

    MediaType(String extension, boolean animated) {
        this.extension = extension;
        this.animated = animated;
    }

    public String extension() {
        return extension;
    }

    public boolean animated() {
        return animated;
    }

    public static MediaType byId(int id) {
        MediaType[] values = values();
        if (id < 0 || id >= values.length) {
            throw new IllegalArgumentException("Bad media type id " + id);
        }
        return values[id];
    }
}

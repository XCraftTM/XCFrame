package dev.xcrafttm.xcframe.common.model;

import java.util.Locale;

/** How an image fills its frame rectangle. */
public enum FitMode {
    /** Fill the whole rectangle, ignoring the aspect ratio. */
    STRETCH,
    /** Keep the aspect ratio, show the whole image, leave empty bars. */
    FIT,
    /** Keep the aspect ratio, cover the whole rectangle, crop the overflow. */
    FILL;

    public static FitMode byId(int id) {
        FitMode[] values = values();
        if (id < 0 || id >= values.length) {
            throw new IllegalArgumentException("Bad fit mode id " + id);
        }
        return values[id];
    }

    public static FitMode parse(String name) {
        return valueOf(name.toUpperCase(Locale.ROOT));
    }
}

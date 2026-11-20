package dev.xcrafttm.xcframe.paper.fallback;

/**
 * Vanilla map colours (26.3: 62 base colours × 4 brightness levels, read from the decompiled MapColor class) and
 * conversion of ARGB pixels into map colour bytes, with optional Floyd–Steinberg dithering. Own implementation:
 * Bukkit's MapPalette is deprecated for removal.
 */
public final class MapPalette {

    /** Base colours by id; id 0 is "none" (transparent). */
    private static final int[] BASE = {
            0x000000, 0x7FB238, 0xF7E9A3, 0xC7C7C7, 0xFF0000, 0xA0A0FF, 0xA7A7A7, 0x007C00, 0xFFFFFF, 0xA4A8B8,
            0x976D4D, 0x707070, 0x4040FF, 0x8F7748, 0xFFFCF5, 0xD87F33, 0xB24CD8, 0x6699D8, 0xE5E533, 0x7FCC19,
            0xF27FA5, 0x4C4C4C, 0x999999, 0x4C7F99, 0x7F3FB2, 0x334CB2, 0x664C33, 0x667F33, 0x993333, 0x191919,
            0xFAEE4D, 0x5CDBD5, 0x4A80FF, 0x00D93A, 0x815631, 0x700200, 0xD1B1A1, 0x9F5224, 0x95576C, 0x706C8A,
            0xBA8524, 0x677535, 0xA04D4E, 0x392923, 0x876B62, 0x575C5C, 0x7A4958, 0x4C3E5C, 0x4C3223, 0x4C522A,
            0x8E3C2E, 0x251610, 0xBD3031, 0x943F61, 0x5C191D, 0x167E86, 0x3A8E8C, 0x562C3E, 0x14B485, 0x646464,
            0xD8AF93, 0x7FA796
    };
    /** Brightness modifiers in id order: LOW, NORMAL, HIGH, LOWEST. */
    private static final int[] BRIGHTNESS = {180, 220, 255, 135};

    /** RGB of every map colour byte (index = unsigned byte). Entries 0..3 are transparent. */
    static final int[] RGB = new int[BASE.length * 4];
    /** Nearest colour for each 5-bit-per-channel RGB value. */
    private static final byte[] LOOKUP = new byte[32 * 32 * 32];

    static {
        for (int base = 0; base < BASE.length; base++) {
            for (int b = 0; b < 4; b++) {
                int c = BASE[base];
                int m = BRIGHTNESS[b];
                int r = ((c >> 16) & 0xFF) * m / 255;
                int g = ((c >> 8) & 0xFF) * m / 255;
                int bl = (c & 0xFF) * m / 255;
                RGB[base * 4 + b] = r << 16 | g << 8 | bl;
            }
        }
        for (int i = 0; i < LOOKUP.length; i++) {
            int r = ((i >> 10) & 31) << 3 | 4;
            int g = ((i >> 5) & 31) << 3 | 4;
            int b = (i & 31) << 3 | 4;
            LOOKUP[i] = nearestExact(r, g, b);
        }
    }

    private MapPalette() {
    }

    public static int colorCount() {
        return RGB.length;
    }

    /** Exact nearest map colour (never a transparent id) using the "redmean" perceptual distance. */
    static byte nearestExact(int r, int g, int b) {
        int best = 4;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 4; i < RGB.length; i++) {
            int c = RGB[i];
            int cr = (c >> 16) & 0xFF;
            int cg = (c >> 8) & 0xFF;
            int cb = c & 0xFF;
            long rm = (r + cr) / 2;
            long dr = r - cr;
            long dg = g - cg;
            long db = b - cb;
            long d = ((512 + rm) * dr * dr >> 8) + 4 * dg * dg + ((767 - rm) * db * db >> 8);
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        return (byte) best;
    }

    static byte nearest(int r, int g, int b) {
        r = clamp(r);
        g = clamp(g);
        b = clamp(b);
        return LOOKUP[(r >> 3) << 10 | (g >> 3) << 5 | (b >> 3)];
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }

    /**
     * Converts an ARGB canvas into map colour bytes (row-major). Pixels with alpha below 128 become transparent
     * (byte 0); with {@code dither} the colour error is spread to neighbours (Floyd–Steinberg).
     */
    public static byte[] convert(int[] argb, int width, int height, boolean dither) {
        byte[] out = new byte[width * height];
        if (!dither) {
            for (int i = 0; i < argb.length; i++) {
                int p = argb[i];
                out[i] = (p >>> 24) < 128 ? 0 : nearest((p >> 16) & 0xFF, (p >> 8) & 0xFF, p & 0xFF);
            }
            return out;
        }
        float[] err = new float[(width + 2) * 3 * 2]; // two rows of error, padded by one pixel each side
        int stride = (width + 2) * 3;
        for (int y = 0; y < height; y++) {
            int cur = (y & 1) * stride;
            int next = ((y + 1) & 1) * stride;
            java.util.Arrays.fill(err, next, next + stride, 0f);
            for (int x = 0; x < width; x++) {
                int p = argb[y * width + x];
                if ((p >>> 24) < 128) {
                    out[y * width + x] = 0;
                    continue;
                }
                int e = cur + (x + 1) * 3;
                float r = ((p >> 16) & 0xFF) + err[e];
                float g = ((p >> 8) & 0xFF) + err[e + 1];
                float b = (p & 0xFF) + err[e + 2];
                byte color = nearest(Math.round(r), Math.round(g), Math.round(b));
                out[y * width + x] = color;
                int c = RGB[color & 0xFF];
                float er = r - ((c >> 16) & 0xFF);
                float eg = g - ((c >> 8) & 0xFF);
                float eb = b - (c & 0xFF);
                spread(err, cur + (x + 2) * 3, er, eg, eb, 7f / 16);
                spread(err, next + x * 3, er, eg, eb, 3f / 16);
                spread(err, next + (x + 1) * 3, er, eg, eb, 5f / 16);
                spread(err, next + (x + 2) * 3, er, eg, eb, 1f / 16);
            }
        }
        return out;
    }

    private static void spread(float[] err, int i, float r, float g, float b, float f) {
        err[i] += r * f;
        err[i + 1] += g * f;
        err[i + 2] += b * f;
    }

    /** RGB of a map colour byte (for tests and previews). */
    public static int rgb(byte color) {
        return RGB[color & 0xFF];
    }
}

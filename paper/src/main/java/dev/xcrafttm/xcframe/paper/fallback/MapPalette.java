package dev.xcrafttm.xcframe.paper.fallback;

import java.util.Arrays;

/**
 * Vanilla map colours (26.3: 62 base colours × 4 brightness levels) and conversion of ARGB pixels into map colour
 * bytes using a 6-bit Oklab perceptual lookup table and serpentine Floyd–Steinberg dithering. Own implementation:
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
    /** Max accumulated dither error per channel; prevents colour halos bleeding across sharp edges. */
    private static final float MAX_ERR = 48f;

    /** RGB of every map colour byte (index = unsigned byte). Entries 0..3 are transparent. */
    static final int[] RGB = new int[BASE.length * 4];
    private static final double[] SRGB_TO_LIN = new double[256];
    private static final float[] OK_L = new float[RGB.length];
    private static final float[] OK_A = new float[RGB.length];
    private static final float[] OK_B = new float[RGB.length];
    /** Nearest colour for each 6-bit-per-channel RGB value (256 KiB). */
    private static final byte[] LOOKUP = new byte[64 * 64 * 64];

    static {
        for (int i = 0; i < 256; i++) {
            double s = i / 255.0;
            SRGB_TO_LIN[i] = s <= 0.04045 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
        }
        float[] lab = new float[3];
        for (int base = 0; base < BASE.length; base++) {
            for (int b = 0; b < 4; b++) {
                int idx = base * 4 + b;
                int c = BASE[base];
                int m = BRIGHTNESS[b];
                int r = ((c >> 16) & 0xFF) * m / 255;
                int g = ((c >> 8) & 0xFF) * m / 255;
                int bl = (c & 0xFF) * m / 255;
                RGB[idx] = r << 16 | g << 8 | bl;
                rgbToOklab(r, g, bl, lab);
                OK_L[idx] = lab[0];
                OK_A[idx] = lab[1];
                OK_B[idx] = lab[2];
            }
        }
        for (int r6 = 0; r6 < 64; r6++) {
            int r = (r6 << 2) | (r6 >> 4);
            for (int g6 = 0; g6 < 64; g6++) {
                int g = (g6 << 2) | (g6 >> 4);
                int baseIdx = (r6 << 12) | (g6 << 6);
                for (int b6 = 0; b6 < 64; b6++) {
                    int b = (b6 << 2) | (b6 >> 4);
                    LOOKUP[baseIdx | b6] = nearestExact(r, g, b, lab);
                }
            }
        }
    }

    private MapPalette() {
    }

    public static int colorCount() {
        return RGB.length;
    }

    private static void rgbToOklab(int r, int g, int b, float[] out) {
        double lr = SRGB_TO_LIN[r];
        double lg = SRGB_TO_LIN[g];
        double lb = SRGB_TO_LIN[b];
        double l = Math.cbrt(0.4122214708 * lr + 0.5363325363 * lg + 0.0514459929 * lb);
        double m = Math.cbrt(0.2119034982 * lr + 0.6806995451 * lg + 0.1073969566 * lb);
        double s = Math.cbrt(0.0883024619 * lr + 0.2817188376 * lg + 0.6299787005 * lb);
        out[0] = (float) (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s);
        out[1] = (float) (1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s);
        out[2] = (float) (0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s);
    }

    /** Exact nearest map colour (never a transparent id) in Oklab perceptual space. */
    static byte nearestExact(int r, int g, int b) {
        return nearestExact(r, g, b, new float[3]);
    }

    private static byte nearestExact(int r, int g, int b, float[] lab) {
        rgbToOklab(clamp(r), clamp(g), clamp(b), lab);
        float ql = lab[0];
        float qa = lab[1];
        float qb = lab[2];
        int best = 4;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 4; i < RGB.length; i++) {
            float dl = ql - OK_L[i];
            float da = qa - OK_A[i];
            float db = qb - OK_B[i];
            float d = dl * dl + da * da + db * db;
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
        return LOOKUP[(r >> 2) << 12 | (g >> 2) << 6 | (b >> 2)];
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }

    private static float clampErr(float v) {
        return Math.max(-MAX_ERR, Math.min(MAX_ERR, v));
    }

    /**
     * Converts an ARGB canvas into map colour bytes (row-major). Pixels with alpha below 128 become transparent
     * (byte 0); with {@code dither}, serpentine Floyd–Steinberg spreads clamped colour error to neighbours without
     * directional striping.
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
        int stride = (width + 2) * 3;
        float[] err = new float[stride * 2]; // two rows of error, padded by one pixel each side
        for (int y = 0; y < height; y++) {
            int cur = (y & 1) * stride;
            int next = ((y + 1) & 1) * stride;
            Arrays.fill(err, next, next + stride, 0f);
            boolean forward = (y & 1) == 0;
            int startX = forward ? 0 : width - 1;
            int endX = forward ? width : -1;
            int stepX = forward ? 1 : -1;
            int rowBase = y * width;
            for (int x = startX; x != endX; x += stepX) {
                int p = argb[rowBase + x];
                if ((p >>> 24) < 128) {
                    out[rowBase + x] = 0;
                    continue;
                }
                int e = cur + (x + 1) * 3;
                float r = ((p >> 16) & 0xFF) + clampErr(err[e]);
                float g = ((p >> 8) & 0xFF) + clampErr(err[e + 1]);
                float b = (p & 0xFF) + clampErr(err[e + 2]);
                byte color = nearest(Math.round(r), Math.round(g), Math.round(b));
                out[rowBase + x] = color;
                int c = RGB[color & 0xFF];
                float er = clampErr(r - ((c >> 16) & 0xFF));
                float eg = clampErr(g - ((c >> 8) & 0xFF));
                float eb = clampErr(b - (c & 0xFF));
                spread(err, cur + (x + 1 + stepX) * 3, er, eg, eb, 7f / 16);
                spread(err, next + (x + 1 - stepX) * 3, er, eg, eb, 3f / 16);
                spread(err, next + (x + 1) * 3, er, eg, eb, 5f / 16);
                spread(err, next + (x + 1 + stepX) * 3, er, eg, eb, 1f / 16);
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

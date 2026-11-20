package dev.xcrafttm.xcframe.common.media;

import java.util.List;

/**
 * Fully composited frames as ARGB pixel arrays (row-major, {@code width * height}). A still image has one frame.
 *
 * @param delaysMs display time per frame in milliseconds
 */
public record DecodedMedia(int width, int height, List<int[]> frames, int[] delaysMs) {

    public boolean animated() {
        return frames.size() > 1;
    }

    public long totalDurationMs() {
        long total = 0;
        for (int delay : delaysMs) {
            total += delay;
        }
        return total;
    }

    /** Frame index shown {@code elapsedMs} after the animation started, looping forever. */
    public int frameAt(long elapsedMs) {
        return frameAt(delaysMs, elapsedMs);
    }

    public static int frameAt(int[] delaysMs, long elapsedMs) {
        if (delaysMs.length <= 1) {
            return 0;
        }
        long total = 0;
        for (int delay : delaysMs) {
            total += delay;
        }
        if (total <= 0) {
            return 0;
        }
        long t = Math.floorMod(elapsedMs, total);
        for (int i = 0; i < delaysMs.length; i++) {
            t -= delaysMs[i];
            if (t < 0) {
                return i;
            }
        }
        return delaysMs.length - 1;
    }
}

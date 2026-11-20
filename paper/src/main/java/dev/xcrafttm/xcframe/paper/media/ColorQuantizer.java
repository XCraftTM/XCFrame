package dev.xcrafttm.xcframe.paper.media;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.IndexColorModel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Median-cut quantisation to at most 255 colours plus one transparent entry (index 0). Pixels with alpha below 128
 * become transparent. Used for re-encoding GIFs that had to be scaled down.
 */
final class ColorQuantizer {

    private static final int MAX_COLORS = 255;

    private ColorQuantizer() {
    }

    static BufferedImage toIndexed(int[] argb, int width, int height) {
        // Histogram over 5 bits per channel keeps median cut fast on big frames.
        int[] counts = new int[32 * 32 * 32];
        boolean anyTransparent = false;
        for (int p : argb) {
            if ((p >>> 24) < 128) {
                anyTransparent = true;
                continue;
            }
            counts[key(p)]++;
        }
        List<int[]> colors = new ArrayList<>();
        for (int k = 0; k < counts.length; k++) {
            if (counts[k] > 0) {
                colors.add(new int[]{(k >> 10) & 31, (k >> 5) & 31, k & 31, counts[k]});
            }
        }
        List<List<int[]>> boxes = new ArrayList<>();
        if (!colors.isEmpty()) {
            boxes.add(colors);
        }
        while (boxes.size() < MAX_COLORS) {
            int best = -1;
            int bestRange = 0;
            for (int i = 0; i < boxes.size(); i++) {
                List<int[]> box = boxes.get(i);
                if (box.size() < 2) {
                    continue;
                }
                int range = widestRange(box)[1];
                if (range > bestRange) {
                    bestRange = range;
                    best = i;
                }
            }
            if (best < 0) {
                break;
            }
            List<int[]> box = boxes.remove(best);
            int channel = widestRange(box)[0];
            box.sort(Comparator.comparingInt(c -> c[channel]));
            long total = 0;
            for (int[] c : box) {
                total += c[3];
            }
            long half = 0;
            int split = 1;
            for (int i = 0; i < box.size() - 1; i++) {
                half += box.get(i)[3];
                if (half * 2 >= total) {
                    split = i + 1;
                    break;
                }
                split = i + 1;
            }
            boxes.add(new ArrayList<>(box.subList(0, split)));
            boxes.add(new ArrayList<>(box.subList(split, box.size())));
        }

        int size = boxes.size() + 1;
        byte[] r = new byte[size];
        byte[] g = new byte[size];
        byte[] b = new byte[size];
        short[] lookup = new short[counts.length];
        Arrays.fill(lookup, (short) 1);
        for (int i = 0; i < boxes.size(); i++) {
            long sr = 0;
            long sg = 0;
            long sb = 0;
            long n = 0;
            for (int[] c : boxes.get(i)) {
                sr += (long) c[0] * c[3];
                sg += (long) c[1] * c[3];
                sb += (long) c[2] * c[3];
                n += c[3];
                lookup[(c[0] << 10) | (c[1] << 5) | c[2]] = (short) (i + 1);
            }
            r[i + 1] = (byte) expand(sr / n);
            g[i + 1] = (byte) expand(sg / n);
            b[i + 1] = (byte) expand(sb / n);
        }
        IndexColorModel model = anyTransparent
                ? new IndexColorModel(8, size, r, g, b, 0)
                : new IndexColorModel(8, size, r, g, b);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_INDEXED, model);
        byte[] data = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < argb.length; i++) {
            int p = argb[i];
            data[i] = (p >>> 24) < 128 ? 0 : (byte) lookup[key(p)];
        }
        return image;
    }

    private static int key(int p) {
        return (((p >> 19) & 31) << 10) | (((p >> 11) & 31) << 5) | ((p >> 3) & 31);
    }

    private static int expand(long five) {
        return (int) ((five << 3) | (five >> 2));
    }

    /** {channel, range} of the channel with the largest spread. */
    private static int[] widestRange(List<int[]> box) {
        int[] min = {31, 31, 31};
        int[] max = {0, 0, 0};
        for (int[] c : box) {
            for (int ch = 0; ch < 3; ch++) {
                min[ch] = Math.min(min[ch], c[ch]);
                max[ch] = Math.max(max[ch], c[ch]);
            }
        }
        int channel = 0;
        for (int ch = 1; ch < 3; ch++) {
            if (max[ch] - min[ch] > max[channel] - min[channel]) {
                channel = ch;
            }
        }
        return new int[]{channel, max[channel] - min[channel]};
    }
}

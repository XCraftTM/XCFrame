package dev.xcrafttm.xcframe.paper.fallback;

import dev.xcrafttm.xcframe.common.geometry.FitLayout;
import dev.xcrafttm.xcframe.common.geometry.FrameGeometry;
import dev.xcrafttm.xcframe.common.geometry.Vec3;
import dev.xcrafttm.xcframe.common.media.DecodedMedia;
import dev.xcrafttm.xcframe.common.model.Facing;
import dev.xcrafttm.xcframe.common.model.FitMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns a frame into 128×128 map tiles, one per wall block it covers. Each map pixel integrates the exact source
 * image area it covers (premultiplied-alpha box filter when downscaling, clean sub-pixel blending when upscaling)
 * so high-resolution images and fine text stay as legible as vanilla's 128 px/block map limit allows. The whole
 * canvas is dithered at once so tile edges do not show seams.
 *
 * <p>Vanilla draws a map in an item frame (item rotation 0) with its columns along the facing's base "right" vector
 * and its rows along base "down", for walls, floors and ceilings alike (worked out from ItemFrameRenderer in 26.3).
 */
public final class MapRender {

    public static final int SIZE = 128;

    /** Geometry input, independent of Bukkit. */
    public record Shape(int x, int y, int z, Facing facing, int rotation, double width, double height,
                        double offsetU, double offsetV, FitMode fit) {
    }

    /** One wall block: where the fake item frame goes, and its map colours per animation frame. */
    public record Tile(int x, int y, int z, byte[][] colors) {
    }

    /** All tiles of one frame plus the (possibly thinned out) animation timing. */
    public record Result(List<Tile> tiles, int[] delaysMs) {

        public int frames() {
            return delaysMs.length;
        }
    }

    private MapRender() {
    }

    /** Which animation frames to keep so that tiles × frames stays within {@code maxMaps}. */
    public static int[] pickFrames(int frameCount, int tileCount, int maxFrames, int maxMaps) {
        int allowed = Math.max(1, Math.min(maxFrames, maxMaps / Math.max(1, tileCount)));
        int keep = Math.min(frameCount, allowed);
        int[] picked = new int[keep];
        for (int i = 0; i < keep; i++) {
            picked[i] = (int) ((long) i * frameCount / keep);
        }
        return picked;
    }

    public static int tileCount(Shape s) {
        return FrameGeometry.tiles(s.x(), s.y(), s.z(), s.facing(), s.rotation(), s.width(), s.height(),
                s.offsetU(), s.offsetV()).size();
    }

    public static Result render(Shape s, DecodedMedia media, int maxFrames, int maxMaps, boolean dither) {
        List<FrameGeometry.Tile> blocks = FrameGeometry.tiles(s.x(), s.y(), s.z(), s.facing(), s.rotation(),
                s.width(), s.height(), s.offsetU(), s.offsetV());
        Vec3[] base = FrameGeometry.baseBasis(s.facing());
        Vec3 right = base[0];
        Vec3 up = base[1];
        Vec3 normal = new Vec3(s.facing().dx(), s.facing().dy(), s.facing().dz());
        Vec3 anchor = new Vec3(s.x(), s.y(), s.z());

        // Grid position of every tile in the unrotated basis.
        int gxMin = Integer.MAX_VALUE;
        int gxMax = Integer.MIN_VALUE;
        int gyMin = Integer.MAX_VALUE;
        int gyMax = Integer.MIN_VALUE;
        int[][] grid = new int[blocks.size()][2];
        for (int i = 0; i < blocks.size(); i++) {
            FrameGeometry.Tile t = blocks.get(i);
            Vec3 d = new Vec3(t.x(), t.y(), t.z()).subtract(anchor);
            int gx = (int) Math.round(d.dot(right));
            int gy = (int) Math.round(d.dot(up));
            grid[i][0] = gx;
            grid[i][1] = gy;
            gxMin = Math.min(gxMin, gx);
            gxMax = Math.max(gxMax, gx);
            gyMin = Math.min(gyMin, gy);
            gyMax = Math.max(gyMax, gy);
        }
        int canvasW = (gxMax - gxMin + 1) * SIZE;
        int canvasH = (gyMax - gyMin + 1) * SIZE;

        FrameGeometry frame = new FrameGeometry(s.x(), s.y(), s.z(), s.facing(), s.rotation(), s.width(), s.height(),
                s.offsetU(), s.offsetV(), 0);
        Vec3 frameOrigin = frame.point(0, 0);
        Vec3 faceCorner = new Vec3(s.x() + 0.5, s.y() + 0.5, s.z() + 0.5).add(normal.scale(0.5))
                .subtract(right.scale(0.5)).subtract(up.scale(0.5));
        FitLayout layout = FitLayout.of(s.fit(), s.width(), s.height(), media.width(), media.height());

        int mediaW = media.width();
        int mediaH = media.height();
        double scaleX = (layout.texU1() - layout.texU0()) / Math.max(1e-9, layout.quadU1() - layout.quadU0());
        double scaleY = (layout.texV1() - layout.texV0()) / Math.max(1e-9, layout.quadV1() - layout.quadV0());
        // Half-footprint of one map pixel in source image pixel coordinates.
        double rx = 0.5 * (scaleX * mediaW) / (SIZE * s.width());
        double ry = 0.5 * (scaleY * mediaH) / (SIZE * s.height());

        // Precompute source coordinates for every canvas pixel (NaN = outside image / transparent).
        double[] srcX = new double[canvasW * canvasH];
        double[] srcY = new double[canvasW * canvasH];
        for (int cy = 0; cy < canvasH; cy++) {
            double gv = gyMax + 1 - (cy + 0.5) / SIZE;
            int rowBase = cy * canvasW;
            for (int cx = 0; cx < canvasW; cx++) {
                double gu = gxMin + (cx + 0.5) / SIZE;
                Vec3 p = faceCorner.add(right.scale(gu)).add(up.scale(gv)).subtract(frameOrigin);
                double u = p.dot(frame.right()) / s.width();
                double v = p.dot(frame.up()) / s.height();
                double[] tex = layout.texCoord(u, v);
                if (tex == null || u < 0 || u > 1 || v < 0 || v > 1) {
                    srcX[rowBase + cx] = Double.NaN;
                } else {
                    srcX[rowBase + cx] = tex[0] * mediaW;
                    srcY[rowBase + cx] = tex[1] * mediaH;
                }
            }
        }

        int[] picked = pickFrames(media.frames().size(), blocks.size(), maxFrames, maxMaps);
        int[] delays = new int[picked.length];
        int[] allDelays = media.delaysMs();
        for (int i = 0; i < picked.length; i++) {
            int end = i + 1 < picked.length ? picked[i + 1] : allDelays.length;
            int sum = 0;
            for (int f = picked[i]; f < end; f++) {
                sum += allDelays[f];
            }
            delays[i] = picked.length == 1 ? 0 : Math.max(50, sum);
        }

        byte[][][] colors = new byte[blocks.size()][picked.length][];
        int[] canvas = new int[canvasW * canvasH];
        for (int f = 0; f < picked.length; f++) {
            int[] pixels = media.frames().get(picked[f]);
            for (int i = 0; i < canvas.length; i++) {
                double sx = srcX[i];
                if (Double.isNaN(sx)) {
                    canvas[i] = 0;
                } else {
                    double sy = srcY[i];
                    canvas[i] = sampleArea(pixels, mediaW, mediaH,
                            Math.max(0.0, sx - rx), Math.max(0.0, sy - ry),
                            Math.min(mediaW, sx + rx), Math.min(mediaH, sy + ry));
                }
            }
            byte[] mapped = MapPalette.convert(canvas, canvasW, canvasH, dither);
            for (int t = 0; t < blocks.size(); t++) {
                int ox = (grid[t][0] - gxMin) * SIZE;
                int oy = (gyMax - grid[t][1]) * SIZE;
                byte[] tile = new byte[SIZE * SIZE];
                for (int py = 0; py < SIZE; py++) {
                    System.arraycopy(mapped, (oy + py) * canvasW + ox, tile, py * SIZE, SIZE);
                }
                colors[t][f] = tile;
            }
        }
        List<Tile> tiles = new ArrayList<>(blocks.size());
        for (int t = 0; t < blocks.size(); t++) {
            FrameGeometry.Tile b = blocks.get(t);
            tiles.add(new Tile(b.x(), b.y(), b.z(), colors[t]));
        }
        return new Result(tiles, delays);
    }

    /**
     * Exact area-weighted box average over {@code [x0, x1] × [y0, y1]} in source pixel coordinates, using
     * premultiplied alpha so transparent borders never bleed dark.
     */
    private static int sampleArea(int[] pixels, int w, int h, double x0, double y0, double x1, double y1) {
        if (x1 <= x0 || y1 <= y0) {
            int ix = Math.clamp((int) x0, 0, w - 1);
            int iy = Math.clamp((int) y0, 0, h - 1);
            return pixels[iy * w + ix];
        }
        int ix0 = Math.clamp((int) Math.floor(x0), 0, w - 1);
        int iy0 = Math.clamp((int) Math.floor(y0), 0, h - 1);
        int ix1 = Math.clamp((int) Math.ceil(x1) - 1, ix0, w - 1);
        int iy1 = Math.clamp((int) Math.ceil(y1) - 1, iy0, h - 1);
        if (ix0 == ix1 && iy0 == iy1) {
            return pixels[iy0 * w + ix0];
        }
        double totalArea = 0;
        double sumA = 0;
        double sumR = 0;
        double sumG = 0;
        double sumB = 0;
        for (int iy = iy0; iy <= iy1; iy++) {
            double wy = Math.min(iy + 1.0, y1) - Math.max(iy, y0);
            int row = iy * w;
            for (int ix = ix0; ix <= ix1; ix++) {
                double wx = Math.min(ix + 1.0, x1) - Math.max(ix, x0);
                double area = wx * wy;
                int p = pixels[row + ix];
                int a = p >>> 24;
                totalArea += area;
                if (a > 0) {
                    double wa = area * a;
                    sumA += wa;
                    sumR += wa * ((p >> 16) & 0xFF);
                    sumG += wa * ((p >> 8) & 0xFF);
                    sumB += wa * (p & 0xFF);
                }
            }
        }
        if (totalArea <= 0 || sumA <= 0) {
            return 0;
        }
        int a = Math.clamp((int) Math.round(sumA / totalArea), 0, 255);
        int r = Math.clamp((int) Math.round(sumR / sumA), 0, 255);
        int g = Math.clamp((int) Math.round(sumG / sumA), 0, 255);
        int b = Math.clamp((int) Math.round(sumB / sumA), 0, 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}

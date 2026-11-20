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
 * Turns a frame into 128×128 map tiles, one per wall block it covers. Each map pixel is sampled straight from the
 * frame geometry, so rotation, offsets, fractional sizes and fit modes all work. The whole canvas is dithered at once
 * so tile edges do not show seams.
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

        // Per canvas pixel: index into the source image, or -1 (transparent). Same for every animation frame.
        int[] source = new int[canvasW * canvasH];
        for (int cy = 0; cy < canvasH; cy++) {
            double gv = gyMax + 1 - (cy + 0.5) / SIZE;
            for (int cx = 0; cx < canvasW; cx++) {
                double gu = gxMin + (cx + 0.5) / SIZE;
                Vec3 p = faceCorner.add(right.scale(gu)).add(up.scale(gv)).subtract(frameOrigin);
                double u = p.dot(frame.right()) / s.width();
                double v = p.dot(frame.up()) / s.height();
                double[] tex = layout.texCoord(u, v);
                if (tex == null || u < 0 || u > 1 || v < 0 || v > 1) {
                    source[cy * canvasW + cx] = -1;
                } else {
                    int ix = Math.min(media.width() - 1, (int) (tex[0] * media.width()));
                    int iy = Math.min(media.height() - 1, (int) (tex[1] * media.height()));
                    source[cy * canvasW + cx] = iy * media.width() + ix;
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
                int src = source[i];
                canvas[i] = src < 0 ? 0 : pixels[src];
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
}

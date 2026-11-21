package dev.xcrafttm.xcframe.paper.fallback;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.xcrafttm.xcframe.common.media.DecodedMedia;
import dev.xcrafttm.xcframe.common.model.Facing;
import dev.xcrafttm.xcframe.common.model.FitMode;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class MapRenderTest {

    @Test
    void paletteHas248ColoursAndExactMatches() {
        assertEquals(248, MapPalette.colorCount());
        for (int i = 4; i < MapPalette.colorCount(); i++) {
            int c = MapPalette.RGB[i];
            byte found = MapPalette.nearestExact((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF);
            assertEquals(c, MapPalette.rgb(found), "colour " + i);
        }
    }

    @Test
    void transparentPixelsStayTransparent() {
        byte[] out = MapPalette.convert(new int[]{0x00FFFFFF, 0xFFFFFFFF}, 2, 1, true);
        assertEquals(0, out[0]);
        assertNotEquals(0, out[1]);
    }

    @Test
    void ditheringKeepsTheAverageColour() {
        // A grey that is not in the palette: dithering should mix neighbours so the mean stays close.
        int grey = 0xFF000000 | 0x60 << 16 | 0x60 << 8 | 0x60;
        int[] canvas = new int[64 * 64];
        Arrays.fill(canvas, grey);
        byte[] plain = MapPalette.convert(canvas, 64, 64, false);
        byte[] dithered = MapPalette.convert(canvas, 64, 64, true);
        double plainError = Math.abs(mean(plain) - 0x60);
        double ditherError = Math.abs(mean(dithered) - 0x60);
        assertTrue(ditherError <= plainError + 0.5, "dither " + ditherError + " vs plain " + plainError);
        assertTrue(ditherError < 3, "mean error " + ditherError);
    }

    private static double mean(byte[] colors) {
        double sum = 0;
        for (byte c : colors) {
            sum += (MapPalette.rgb(c) >> 16) & 0xFF;
        }
        return sum / colors.length;
    }

    private static DecodedMedia quadrants() {
        // 2×2 image: top-left red, top-right green, bottom-left blue, bottom-right white.
        int[] px = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF};
        return new DecodedMedia(2, 2, List.of(px), new int[]{0});
    }

    private static int at(MapRender.Tile tile, int px, int py) {
        return MapPalette.rgb(tile.colors()[0][py * MapRender.SIZE + px]);
    }

    @Test
    void wallTileIsUprightAndNotMirrored() {
        MapRender.Result r = MapRender.render(new MapRender.Shape(0, 64, 0, Facing.SOUTH, 0, 1, 1, 0, 0,
                FitMode.STRETCH), quadrants(), 10, 100, false);
        assertEquals(1, r.tiles().size());
        MapRender.Tile t = r.tiles().getFirst();
        assertEquals(0, t.z(), "tiles are wall blocks; the item frame goes one block in front");
        assertEquals(MapPalette.rgb(MapPalette.nearest(255, 0, 0)), at(t, 10, 10));
        assertEquals(MapPalette.rgb(MapPalette.nearest(0, 255, 0)), at(t, 117, 10));
        assertEquals(MapPalette.rgb(MapPalette.nearest(0, 0, 255)), at(t, 10, 117));
        assertEquals(MapPalette.rgb(MapPalette.nearest(255, 255, 255)), at(t, 117, 117));
    }

    @Test
    void twoTilesSplitTheImage() {
        MapRender.Result r = MapRender.render(new MapRender.Shape(0, 64, 0, Facing.NORTH, 0, 2, 1, 0, 0,
                FitMode.STRETCH), quadrants(), 10, 100, false);
        assertEquals(2, r.tiles().size());
        // North wall: right is -x, so the first tile (anchor) shows the left half.
        MapRender.Tile left = r.tiles().get(0);
        MapRender.Tile right = r.tiles().get(1);
        assertEquals(0, left.x());
        assertEquals(-1, right.x());
        assertEquals(MapPalette.rgb(MapPalette.nearest(255, 0, 0)), at(left, 64, 10));
        assertEquals(MapPalette.rgb(MapPalette.nearest(0, 255, 0)), at(right, 64, 10));
    }

    @Test
    void rotatedFrameRotatesTheMapPixels() {
        // Quarter turn clockwise: the image's top-left (red) moves to the top-right of the tile.
        MapRender.Result r = MapRender.render(new MapRender.Shape(0, 64, 0, Facing.SOUTH, 1, 1, 1, 0, 0,
                FitMode.STRETCH), quadrants(), 10, 100, false);
        MapRender.Tile t = r.tiles().getFirst();
        assertEquals(MapPalette.rgb(MapPalette.nearest(255, 0, 0)), at(t, 117, 10));
        assertEquals(MapPalette.rgb(MapPalette.nearest(0, 0, 255)), at(t, 10, 10));
    }

    @Test
    void fitLeavesTransparentBars() {
        DecodedMedia wide = new DecodedMedia(4, 1, List.of(new int[]{-1, -1, -1, -1}), new int[]{0});
        MapRender.Result r = MapRender.render(new MapRender.Shape(0, 64, 0, Facing.SOUTH, 0, 1, 1, 0, 0,
                FitMode.FIT), wide, 10, 100, false);
        byte[] colors = r.tiles().getFirst().colors()[0];
        assertEquals(0, colors[5 * MapRender.SIZE + 64], "top bar");
        assertNotEquals(0, colors[64 * MapRender.SIZE + 64], "middle row");
    }

    @Test
    void framesAreThinnedToTheMapBudget() {
        assertArrayEquals(new int[]{0, 1, 2}, MapRender.pickFrames(3, 4, 10, 100));
        int[] picked = MapRender.pickFrames(100, 10, 60, 200);
        assertEquals(20, picked.length);
        assertEquals(0, picked[0]);
        assertEquals(1, MapRender.pickFrames(100, 500, 60, 200).length);
    }

    @Test
    void downsamplingAveragesFineDetailsInsteadOfPointSampling() {
        // 512×512 black-and-white 1px checkerboard shrunk onto a 128×128 tile:
        // nearest-neighbor would pick all-black or all-white; area averaging produces mid-grey (~128).
        int w = 512;
        int[] px = new int[w * w];
        for (int y = 0; y < w; y++) {
            for (int x = 0; x < w; x++) {
                px[y * w + x] = ((x ^ y) & 1) == 0 ? 0xFFFFFFFF : 0xFF000000;
            }
        }
        MapRender.Result r = MapRender.render(new MapRender.Shape(0, 64, 0, Facing.SOUTH, 0, 1, 1, 0, 0,
                FitMode.STRETCH), new DecodedMedia(w, w, List.of(px), new int[]{0}), 10, 100, false);
        int rgb = at(r.tiles().getFirst(), 64, 64);
        int red = (rgb >> 16) & 0xFF;
        assertTrue(red > 90 && red < 165, "expected mid-grey average, got red=" + red);
    }
}

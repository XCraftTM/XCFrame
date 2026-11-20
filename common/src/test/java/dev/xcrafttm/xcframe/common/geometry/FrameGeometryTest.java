package dev.xcrafttm.xcframe.common.geometry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.xcrafttm.xcframe.common.model.Facing;
import dev.xcrafttm.xcframe.common.model.FitMode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class FrameGeometryTest {

    private static void assertVec(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x(), actual.x(), 1e-9, "x");
        assertEquals(expected.y(), actual.y(), 1e-9, "y");
        assertEquals(expected.z(), actual.z(), 1e-9, "z");
    }

    @ParameterizedTest
    @EnumSource(Facing.class)
    void basisIsRightHandedForEveryRotation(Facing facing) {
        for (int r = 0; r < 4; r++) {
            Vec3[] b = FrameGeometry.basis(facing, r);
            assertVec(new Vec3(facing.dx(), facing.dy(), facing.dz()), b[0].cross(b[1]));
        }
    }

    @Test
    void clockwiseRotationTurnsUpIntoRight() {
        Vec3[] base = FrameGeometry.basis(Facing.SOUTH, 0);
        Vec3[] turned = FrameGeometry.basis(Facing.SOUTH, 1);
        assertVec(base[0], turned[1]);
    }

    @Test
    void southWallCorners() {
        // Wall block at 0,64,0, frame on its south face, 2 wide, 1 high, no gap.
        FrameGeometry g = new FrameGeometry(0, 64, 0, Facing.SOUTH, 0, 2, 1, 0, 0, 0);
        assertVec(new Vec3(0, 64, 1), g.point(0, 0));
        assertVec(new Vec3(2, 65, 1), g.point(2, 1));
    }

    @Test
    void northWallExtendsWest() {
        // Viewer looks south at a north face: their right is west (-x).
        FrameGeometry g = new FrameGeometry(0, 64, 0, Facing.NORTH, 0, 2, 1, 0, 0, 0);
        assertVec(new Vec3(1, 64, 0), g.point(0, 0));
        assertVec(new Vec3(-1, 64, 0), g.point(2, 0));
    }

    @Test
    void raycastHitsFrontOnly() {
        FrameGeometry g = new FrameGeometry(0, 64, 0, Facing.SOUTH, 0, 2, 2, 0, 0, 0);
        Vec3 eye = new Vec3(1, 65, 5);
        double t = g.raycast(eye, new Vec3(0, 0, -1), 10);
        assertEquals(4, t, 1e-9);
        assertEquals(-1, g.raycast(eye, new Vec3(0, 0, 1), 10), 1e-9);
        assertEquals(-1, g.raycast(new Vec3(5, 65, 5), new Vec3(0, 0, -1), 10), 1e-9);
        assertEquals(-1, g.raycast(eye, new Vec3(0, 0, -1), 3), 1e-9);
    }

    @Test
    void tilesCoverPartialBlocks() {
        List<FrameGeometry.Tile> tiles = FrameGeometry.tiles(0, 64, 0, Facing.SOUTH, 0, 1.5, 1, 0.5, 0);
        assertEquals(2, tiles.size());
        assertEquals(new FrameGeometry.Tile(0, 64, 0, 0, 0), tiles.get(0));
        assertEquals(new FrameGeometry.Tile(1, 64, 0, 1, 0), tiles.get(1));
        assertEquals(36, FrameGeometry.tiles(5, 5, 5, Facing.UP, 3, 6, 6, 0, 0).size());
    }

    @Test
    void spanFindsBottomLeftAnchor() {
        // East wall: right is -z. Corners (0,64,5) and (0,66,2) -> anchor at max z, lowest y.
        FrameGeometry.Span span = FrameGeometry.span(0, 66, 2, 0, 64, 5, Facing.EAST, 0);
        assertNotNull(span);
        assertEquals(new FrameGeometry.Span(0, 64, 5, 4, 3), span);
        assertNull(FrameGeometry.span(0, 64, 0, 1, 64, 0, Facing.EAST, 0));
    }

    @Test
    void floorRotationFollowsPlayer() {
        for (int dir = 0; dir < 4; dir++) {
            int r = FrameGeometry.rotationForPlayer(Facing.UP, dir);
            Vec3 up = FrameGeometry.basis(Facing.UP, r)[1];
            Vec3 forward = switch (dir) {
                case 0 -> new Vec3(0, 0, -1);
                case 1 -> new Vec3(1, 0, 0);
                case 2 -> new Vec3(0, 0, 1);
                default -> new Vec3(-1, 0, 0);
            };
            assertVec(forward, up);
            // On a ceiling the image top points back toward the player.
            Vec3 ceilingUp = FrameGeometry.basis(Facing.DOWN, FrameGeometry.rotationForPlayer(Facing.DOWN, dir))[1];
            assertVec(forward.negate(), ceilingUp);
        }
    }

    @Test
    void fitLayouts() {
        // 16:9 image in a square frame.
        FitLayout fit = FitLayout.of(FitMode.FIT, 4, 4, 1600, 900);
        assertEquals(0, fit.quadU0(), 1e-9);
        assertEquals((1 - 9.0 / 16) / 2, fit.quadV0(), 1e-9);
        assertNull(fit.texCoord(0.5, 0.01));
        FitLayout fill = FitLayout.of(FitMode.FILL, 4, 4, 1600, 900);
        assertEquals((1 - 9.0 / 16) / 2, fill.texU0(), 1e-9);
        assertEquals(1, fill.quadV1(), 1e-9);
        double[] tex = FitLayout.FULL.texCoord(0, 1);
        assertEquals(0, tex[0], 1e-9);
        assertEquals(0, tex[1], 1e-9);
        assertTrue(FitLayout.of(FitMode.STRETCH, 1, 9, 5, 5) == FitLayout.FULL);
    }
}

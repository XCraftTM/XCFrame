package dev.xcrafttm.xcframe.common.geometry;

import dev.xcrafttm.xcframe.common.XCFrameConstants;
import dev.xcrafttm.xcframe.common.model.Facing;
import java.util.ArrayList;
import java.util.List;

/**
 * Where a frame sits in the world.
 *
 * <p>Every facing has a basis (right, up) as seen by a viewer looking at the face, with right × up = normal. A
 * rotation of {@code r} quarter turns clockwise maps it to (right_r, up_r). The image's bottom-left corner sits at
 * the bottom-left corner of the anchor block's face (in the rotated basis), shifted by the offsets, and spans
 * {@code width} along right_r and {@code height} along up_r.
 */
public final class FrameGeometry {

    private final Vec3 right;
    private final Vec3 up;
    private final Vec3 normal;
    private final Vec3 bottomLeft;
    private final double width;
    private final double height;

    public FrameGeometry(int x, int y, int z, Facing facing, int rotation, double width, double height,
                         double offsetU, double offsetV, double wallOffset) {
        Vec3[] basis = basis(facing, rotation);
        this.right = basis[0];
        this.up = basis[1];
        this.normal = new Vec3(facing.dx(), facing.dy(), facing.dz());
        this.width = width;
        this.height = height;
        Vec3 faceCenter = new Vec3(x + 0.5, y + 0.5, z + 0.5).add(normal.scale(0.5 + wallOffset));
        Vec3 faceCorner = faceCenter.subtract(right.scale(0.5)).subtract(up.scale(0.5));
        this.bottomLeft = faceCorner.add(right.scale(offsetU)).add(up.scale(offsetV));
    }

    public FrameGeometry(int x, int y, int z, Facing facing, int rotation, double width, double height,
                         double offsetU, double offsetV) {
        this(x, y, z, facing, rotation, width, height, offsetU, offsetV, XCFrameConstants.WALL_OFFSET);
    }

    /** Unrotated (right, up) for a facing. */
    public static Vec3[] baseBasis(Facing facing) {
        return switch (facing) {
            case SOUTH -> new Vec3[]{new Vec3(1, 0, 0), new Vec3(0, 1, 0)};
            case NORTH -> new Vec3[]{new Vec3(-1, 0, 0), new Vec3(0, 1, 0)};
            case EAST -> new Vec3[]{new Vec3(0, 0, -1), new Vec3(0, 1, 0)};
            case WEST -> new Vec3[]{new Vec3(0, 0, 1), new Vec3(0, 1, 0)};
            case UP -> new Vec3[]{new Vec3(1, 0, 0), new Vec3(0, 0, -1)};
            case DOWN -> new Vec3[]{new Vec3(1, 0, 0), new Vec3(0, 0, 1)};
        };
    }

    /** (right, up) after {@code rotation} quarter turns clockwise. */
    public static Vec3[] basis(Facing facing, int rotation) {
        Vec3[] base = baseBasis(facing);
        Vec3 r = base[0];
        Vec3 u = base[1];
        return switch (rotation & 3) {
            case 0 -> new Vec3[]{r, u};
            case 1 -> new Vec3[]{u.negate(), r};
            case 2 -> new Vec3[]{r.negate(), u.negate()};
            default -> new Vec3[]{u, r.negate()};
        };
    }

    /**
     * Rotation that keeps an image upright for a player placing it on a floor or ceiling.
     *
     * @param horizontalIndex the player's facing: 0 = north, 1 = east, 2 = south, 3 = west
     */
    public static int rotationForPlayer(Facing facing, int horizontalIndex) {
        return switch (facing) {
            case UP -> horizontalIndex & 3;
            case DOWN -> (4 - horizontalIndex) & 3;
            default -> 0;
        };
    }

    public Vec3 right() {
        return right;
    }

    public Vec3 up() {
        return up;
    }

    public Vec3 normal() {
        return normal;
    }

    public double width() {
        return width;
    }

    public double height() {
        return height;
    }

    /** World position of a point given in frame blocks from the image's bottom-left corner. */
    public Vec3 point(double u, double v) {
        return bottomLeft.add(right.scale(u)).add(up.scale(v));
    }

    public Vec3 center() {
        return point(width / 2, height / 2);
    }

    /**
     * Distance along the ray to the front side of the frame, or {@code -1} on a miss. {@code direction} must be
     * normalised.
     */
    public double raycast(Vec3 origin, Vec3 direction, double maxDistance) {
        double denom = direction.dot(normal);
        if (denom >= -1e-9) {
            return -1;
        }
        double t = bottomLeft.subtract(origin).dot(normal) / denom;
        if (t < 0 || t > maxDistance) {
            return -1;
        }
        Vec3 local = origin.add(direction.scale(t)).subtract(bottomLeft);
        double u = local.dot(right);
        double v = local.dot(up);
        return u >= 0 && u <= width && v >= 0 && v <= height ? t : -1;
    }

    /** One wall block covered (fully or partly) by the frame, with the frame-space square it covers. */
    public record Tile(int x, int y, int z, int u, int v) {
    }

    /**
     * Wall blocks behind the frame. Tile (u, v) covers frame space [u, u+1] × [v, v+1] measured from the anchor
     * face corner, so {@code u} and {@code v} include the offsets.
     */
    public static List<Tile> tiles(int x, int y, int z, Facing facing, int rotation, double width, double height,
                                   double offsetU, double offsetV) {
        Vec3[] basis = basis(facing, rotation);
        int u0 = (int) Math.floor(offsetU + 1e-6);
        int u1 = (int) Math.ceil(offsetU + width - 1e-6);
        int v0 = (int) Math.floor(offsetV + 1e-6);
        int v1 = (int) Math.ceil(offsetV + height - 1e-6);
        List<Tile> tiles = new ArrayList<>();
        for (int v = v0; v < v1; v++) {
            for (int u = u0; u < u1; u++) {
                int bx = x + (int) Math.round(basis[0].x() * u + basis[1].x() * v);
                int by = y + (int) Math.round(basis[0].y() * u + basis[1].y() * v);
                int bz = z + (int) Math.round(basis[0].z() * u + basis[1].z() * v);
                tiles.add(new Tile(bx, by, bz, u, v));
            }
        }
        return tiles;
    }

    /** Rectangle spanned by two blocks on the same wall plane. */
    public record Span(int x, int y, int z, int width, int height) {
    }

    /**
     * Turns two corner blocks into an anchor (bottom-left in the rotated basis) and a size, or {@code null} when the
     * blocks are not on one plane for that facing.
     */
    public static Span span(int x1, int y1, int z1, int x2, int y2, int z2, Facing facing, int rotation) {
        Vec3 diff = new Vec3(x2 - x1, y2 - y1, z2 - z1);
        if (Math.abs(diff.dot(new Vec3(facing.dx(), facing.dy(), facing.dz()))) > 1e-9) {
            return null;
        }
        Vec3[] basis = basis(facing, rotation);
        int du = (int) Math.round(diff.dot(basis[0]));
        int dv = (int) Math.round(diff.dot(basis[1]));
        Vec3 anchor = new Vec3(x1, y1, z1).add(basis[0].scale(Math.min(du, 0))).add(basis[1].scale(Math.min(dv, 0)));
        return new Span((int) Math.round(anchor.x()), (int) Math.round(anchor.y()), (int) Math.round(anchor.z()),
                Math.abs(du) + 1, Math.abs(dv) + 1);
    }
}

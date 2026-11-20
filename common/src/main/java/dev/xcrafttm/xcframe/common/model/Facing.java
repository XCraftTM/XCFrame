package dev.xcrafttm.xcframe.common.model;

/** Direction a frame faces (its outward normal). Same order as Minecraft's Direction and BlockFace ids. */
public enum Facing {
    DOWN(0, -1, 0),
    UP(0, 1, 0),
    NORTH(0, 0, -1),
    SOUTH(0, 0, 1),
    WEST(-1, 0, 0),
    EAST(1, 0, 0);

    private final int dx;
    private final int dy;
    private final int dz;

    Facing(int dx, int dy, int dz) {
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
    }

    public int dx() {
        return dx;
    }

    public int dy() {
        return dy;
    }

    public int dz() {
        return dz;
    }

    public boolean isHorizontal() {
        return dy == 0;
    }

    public static Facing byId(int id) {
        Facing[] values = values();
        if (id < 0 || id >= values.length) {
            throw new IllegalArgumentException("Bad facing id " + id);
        }
        return values[id];
    }
}

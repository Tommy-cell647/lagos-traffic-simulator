package lagostraffic;

/** Compass heading on the screen map, listed clockwise. */
enum Direction {
    NORTH(0, -1), EAST(1, 0), SOUTH(0, 1), WEST(-1, 0);

    final int dx;
    final int dy;

    Direction(int dx, int dy) {
        this.dx = dx;
        this.dy = dy;
    }

    Direction right() {
        return values()[(ordinal() + 1) % 4];
    }

    Direction left() {
        return values()[(ordinal() + 3) % 4];
    }

    Direction opposite() {
        return values()[(ordinal() + 2) % 4];
    }

    boolean isEastWest() {
        return dx != 0;
    }
}

package lagostraffic;

/** What a vehicle does at the junction ahead. */
enum Movement {
    STRAIGHT, LEFT, RIGHT;

    static Movement between(Direction from, Direction to) {
        if (to == from) return STRAIGHT;
        if (to == from.left()) return LEFT;
        if (to == from.right()) return RIGHT;
        throw new IllegalArgumentException("U-turn from " + from + " to " + to);
    }
}

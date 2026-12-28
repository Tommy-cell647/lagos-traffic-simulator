package lagostraffic;

/**
 * A set of movements that may safely have green together. No two movements in
 * the same phase cross each other or leave by the same road.
 */
enum Phase {
    MAIN_THROUGH, MAIN_LEFT, CROSS_THROUGH, CROSS_LEFT;

    static Phase of(Direction heading, Movement movement) {
        boolean left = movement == Movement.LEFT;
        if (heading.isEastWest()) return left ? MAIN_LEFT : MAIN_THROUGH;
        return left ? CROSS_LEFT : CROSS_THROUGH;
    }
}

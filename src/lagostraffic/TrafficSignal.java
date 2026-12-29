package lagostraffic;

/**
 * The lights at one junction. Every change of green goes through yellow and an
 * all-red clearance, whichever controller asks for it.
 */
final class TrafficSignal {
    enum State { GREEN, YELLOW, ALL_RED }

    static final double YELLOW_SECONDS = 3;
    static final double ALL_RED_SECONDS = 2;
    static final double CHANGE_SECONDS = YELLOW_SECONDS + ALL_RED_SECONDS;

    private State state = State.GREEN;
    private Phase phase = Phase.MAIN_THROUGH;
    private Phase next = Phase.MAIN_THROUGH;
    private double elapsed;
    private final double[] lastGreen = new double[Phase.values().length];

    State state() {
        return state;
    }

    Phase phase() {
        return phase;
    }

    /** Seconds spent in the current state. */
    double elapsed() {
        return elapsed;
    }

    /** Seconds since the phase last had green; 0 while it has it. */
    double redTime(Phase p, double now) {
        return now - lastGreen[p.ordinal()];
    }

    void changeTo(Phase target) {
        if (state != State.GREEN || target == phase) return;
        next = target;
        state = State.YELLOW;
        elapsed = 0;
    }

    void tick(double dt, double now) {
        elapsed += dt;
        if (state == State.YELLOW && elapsed >= YELLOW_SECONDS) {
            state = State.ALL_RED;
            elapsed = 0;
        } else if (state == State.ALL_RED && elapsed >= ALL_RED_SECONDS) {
            state = State.GREEN;
            phase = next;
            elapsed = 0;
        }
        if (state == State.GREEN) lastGreen[phase.ordinal()] = now;
    }

    /** Whether a vehicle may cross. On yellow, only one too close to stop safely may. */
    boolean allows(Phase wanted, double distanceToLine, double speed) {
        if (wanted != phase) return false;
        return switch (state) {
            case GREEN -> true;
            case YELLOW -> distanceToLine < Math.min(speed * speed / 6, speed * (YELLOW_SECONDS - elapsed));
            case ALL_RED -> false;
        };
    }
}

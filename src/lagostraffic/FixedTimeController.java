package lagostraffic;

/** Conventional lights: the same cycle repeats whatever the traffic is doing. */
final class FixedTimeController implements SignalController {
    /**
     * Green seconds for each phase. The offset delays each junction to the
     * right by a few seconds, giving a "green wave" towards the Island.
     */
    record Plan(double mainThrough, double mainLeft, double crossThrough, double crossLeft, double offset) {
        double green(Phase phase) {
            return switch (phase) {
                case MAIN_THROUGH -> mainThrough;
                case MAIN_LEFT -> mainLeft;
                case CROSS_THROUGH -> crossThrough;
                case CROSS_LEFT -> crossLeft;
            };
        }

        double cycle() {
            return mainThrough + mainLeft + crossThrough + crossLeft
                + Phase.values().length * TrafficSignal.CHANGE_SECONDS;
        }
    }

    /** Best all-round plan found by "tune" (see README), so the baseline is a fair one. */
    static final Plan DEFAULT_PLAN = new Plan(40, 20, 40, 20, 19);

    private final Plan plan;

    FixedTimeController(Plan plan) {
        this.plan = plan;
    }

    @Override
    public void control(Junction junction, double now) {
        junction.signal.changeTo(scheduledPhase(junction, now));
    }

    private Phase scheduledPhase(Junction junction, double now) {
        double cycle = plan.cycle();
        double clock = ((now - junction.column * plan.offset()) % cycle + cycle) % cycle;
        for (Phase phase : Phase.values()) {
            // Each slot is the green plus the change that follows it. The change
            // to the next phase has to start when the green ends.
            clock -= plan.green(phase);
            if (clock < 0) return phase;
            clock -= TrafficSignal.CHANGE_SECONDS;
            if (clock < 0) return Phase.values()[(phase.ordinal() + 1) % Phase.values().length];
        }
        return Phase.MAIN_THROUGH;
    }
}

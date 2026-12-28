package lagostraffic;

/** The traffic control systems being compared. */
enum ControlMode {
    FIXED("Fixed timer"),
    ADAPTIVE("Adaptive"),
    ADAPTIVE_PRIORITY("Adaptive + emergency priority");

    final String label;

    ControlMode(String label) {
        this.label = label;
    }

    SignalController create() {
        return switch (this) {
            case FIXED -> new FixedTimeController(FixedTimeController.DEFAULT_PLAN);
            case ADAPTIVE -> new AdaptiveController(false);
            case ADAPTIVE_PRIORITY -> new AdaptiveController(true);
        };
    }

    @Override
    public String toString() {
        return label;
    }
}

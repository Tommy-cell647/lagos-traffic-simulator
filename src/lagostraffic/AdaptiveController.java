package lagostraffic;

import java.util.List;

/**
 * Sets the lights from the number of vehicles actually on the road.
 *
 * Each phase is scored by the vehicles waiting for it, reduced when the road
 * they want to enter is already full. Green moves to another phase when that
 * phase is clearly needier, when the current one has nobody left, or when a
 * waiting limit is reached. This is a form of "max-pressure" control: every
 * junction decides for itself from its own detectors.
 */
final class AdaptiveController implements SignalController {
    static final double MIN_GREEN = 7;
    static final double MAX_GREEN = 60;
    static final double MAX_RED = 100;
    private static final double EMERGENCY_MIN_GREEN = 4;
    private static final double EMERGENCY_MAX_HOLD = 60;
    /** Length of road before the stop line watched by the detectors, in metres. */
    private static final double DETECTION_RANGE = 150;
    private static final double SWITCH_RATIO = 1.3;
    private static final double SWITCH_MARGIN = 3;

    private final boolean emergencyPriority;

    AdaptiveController(boolean emergencyPriority) {
        this.emergencyPriority = emergencyPriority;
    }

    @Override
    public void control(Junction junction, double now) {
        TrafficSignal signal = junction.signal;
        if (signal.state() != TrafficSignal.State.GREEN) return;
        if (emergencyPriority && handleEmergency(junction)) return;
        if (signal.elapsed() < MIN_GREEN) return;

        Phase current = signal.phase();
        double[] scores = scores(junction);
        double currentScore = scores[current.ordinal()];
        Phase best = null;
        double bestScore = 0;
        Phase overdue = null;
        for (Phase phase : Phase.values()) {
            if (phase == current) continue;
            double score = scores[phase.ordinal()];
            if (score > bestScore) {
                best = phase;
                bestScore = score;
            }
            double red = signal.redTime(phase, now);
            if (score > 0 && red > MAX_RED && (overdue == null || red > signal.redTime(overdue, now))) {
                overdue = phase;
            }
        }
        if (overdue != null) {
            signal.changeTo(overdue);
        } else if (best != null && (currentScore == 0 || signal.elapsed() >= MAX_GREEN
                || bestScore > currentScore * SWITCH_RATIO + SWITCH_MARGIN)) {
            signal.changeTo(best);
        }
    }

    /** Vehicle demand for each phase, in passenger-car units, indexed by phase ordinal. */
    static double[] scores(Junction junction) {
        double[] space = new double[Direction.values().length];
        for (Road out : junction.outgoing.values()) {
            double density = out.density();
            space[out.heading.ordinal()] = 1 - density * density;
        }
        double[] scores = new double[Phase.values().length];
        for (Road road : junction.incoming.values()) {
            for (List<Vehicle> lane : road.lanes) {
                for (Vehicle v : lane) {
                    boolean detected = Road.LENGTH - v.position < DETECTION_RANGE || v.speed < 2;
                    if (!detected) continue;
                    Phase phase = Phase.of(road.heading, v.movement());
                    scores[phase.ordinal()] += v.type.pcu * space[v.nextRoad().heading.ordinal()];
                }
            }
        }
        return scores;
    }

    /** Gives way to approaching emergency vehicles. Returns true if one is being served. */
    private boolean handleEmergency(Junction junction) {
        TrafficSignal signal = junction.signal;
        Phase nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        boolean currentServes = false;
        for (Road road : junction.incoming.values()) {
            for (List<Vehicle> lane : road.lanes) {
                for (Vehicle v : lane) {
                    if (!v.type.isEmergency()) continue;
                    Phase phase = Phase.of(road.heading, v.movement());
                    if (phase == signal.phase()) {
                        currentServes = true;
                    } else if (Road.LENGTH - v.position < nearestDistance) {
                        nearest = phase;
                        nearestDistance = Road.LENGTH - v.position;
                    }
                }
            }
        }
        // Finish serving one emergency before turning to another, within a limit.
        if (currentServes && (nearest == null || signal.elapsed() < EMERGENCY_MAX_HOLD)) return true;
        if (nearest == null) return false;
        if (signal.elapsed() >= EMERGENCY_MIN_GREEN) signal.changeTo(nearest);
        return true;
    }
}

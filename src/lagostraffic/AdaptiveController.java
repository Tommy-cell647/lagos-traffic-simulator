package lagostraffic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
    private static final double EMERGENCY_MAX_HOLD = 45;
    private static final double EMERGENCY_PAUSE = 60;
    /** Length of road before the stop line watched by the detectors, in metres. */
    private static final double DETECTION_RANGE = 150;
    /** Far enough to clear a queue, without holding lights for a vehicle still on the bridge. */
    private static final double EMERGENCY_RANGE = 300;
    private static final double SWITCH_RATIO = 1.3;
    private static final double SWITCH_MARGIN = 3;

    private final boolean emergencyPriority;
    private final Map<Junction, Double> priorityPausedUntil = new HashMap<>();

    AdaptiveController(boolean emergencyPriority) {
        this.emergencyPriority = emergencyPriority;
    }

    @Override
    public void control(Junction junction, double now) {
        TrafficSignal signal = junction.signal;
        if (signal.state() != TrafficSignal.State.GREEN) return;
        if (emergencyPriority && handleEmergency(junction, now)) return;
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

    /** Called for each vehicle on its way to a junction. */
    private interface Approach {
        void vehicle(Vehicle v, Phase phase, double distance, Road leavingBy);
    }

    /**
     * Visits every vehicle approaching a junction. Where a flyover slip road
     * lies just before the junction, the road before that is watched as well.
     */
    private static void approaching(Junction junction, Approach approach) {
        for (Road road : junction.incoming) {
            visit(road, road, 0, approach);
            if (road.from == null || road.from.isSignalled()) continue;
            for (Road feeder : road.from.incoming) {
                visit(feeder, road, road.length + Road.JUNCTION_SIZE, approach);
            }
        }
    }

    private static void visit(Road road, Road last, double beyond, Approach approach) {
        for (List<Vehicle> lane : road.lanes) {
            for (Vehicle v : lane) {
                int leg = v.routeIndex;
                if (road != last) {
                    leg++;
                    if (v.nextRoad() != last) continue;
                }
                Phase phase = Phase.of(last.endHeading, v.movementAt(leg));
                approach.vehicle(v, phase, beyond + road.length - v.position, v.roadAt(leg + 1));
            }
        }
    }

    /** Vehicle demand for each phase, in passenger-car units, indexed by phase ordinal. */
    static double[] scores(Junction junction) {
        double[] space = new double[Direction.values().length];
        for (Road out : junction.outgoing) {
            double density = out.density();
            space[out.heading.ordinal()] = 1 - density * density;
        }
        double[] scores = new double[Phase.values().length];
        approaching(junction, (v, phase, distance, leavingBy) -> {
            if (distance < DETECTION_RANGE || v.speed < 2) {
                scores[phase.ordinal()] += v.type.pcu * space[leavingBy.heading.ordinal()];
            }
        });
        return scores;
    }

    /** Gives way to approaching emergency vehicles. Returns true if one is being served. */
    private boolean handleEmergency(Junction junction, double now) {
        if (now < priorityPausedUntil.getOrDefault(junction, 0.0)) return false;
        TrafficSignal signal = junction.signal;
        Phase[] nearest = new Phase[1];
        double[] nearestDistance = {EMERGENCY_RANGE};
        boolean[] currentServes = new boolean[1];
        approaching(junction, (v, phase, distance, leavingBy) -> {
            if (!v.type.isEmergency() || distance > EMERGENCY_RANGE) return;
            if (phase == signal.phase()) {
                currentServes[0] = true;
            } else if (distance < nearestDistance[0]) {
                nearest[0] = phase;
                nearestDistance[0] = distance;
            }
        });
        if (currentServes[0]) {
            if (signal.elapsed() < EMERGENCY_MAX_HOLD) return true;
            // It has had a long green and is still here, so the road ahead must be
            // full. Holding on would block everyone and could lock up the city.
            priorityPausedUntil.put(junction, now + EMERGENCY_PAUSE);
            return false;
        }
        if (nearest[0] == null) return false;
        if (signal.elapsed() >= EMERGENCY_MIN_GREEN) signal.changeTo(nearest[0]);
        return true;
    }
}

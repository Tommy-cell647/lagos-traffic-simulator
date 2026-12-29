package lagostraffic;

import java.util.ArrayList;
import java.util.List;

/**
 * Detects congestion on every road leading to a junction. The measure is the
 * share of the fullest lane covered by slow or stopped vehicles, smoothed so
 * that an ordinary red light does not count as a jam.
 */
final class CongestionMonitor {
    private static final double SMOOTHING_SECONDS = 30;
    private static final double SECONDS_BEFORE_ALERT = 30;
    /** Traffic below this share of the speed limit counts as slow. */
    private static final double SLOW_SHARE = 0.3;

    record Alert(double time, Road road) {
    }

    private final List<Road> roads;
    private final double[] queueShare;
    private final double[] congestedFor;
    private final boolean[] alerting;
    private final double[] congestedSeconds;
    final List<Alert> alerts = new ArrayList<>();

    CongestionMonitor(RoadNetwork network) {
        roads = network.roads;
        queueShare = new double[roads.size()];
        congestedFor = new double[roads.size()];
        congestedSeconds = new double[roads.size()];
        alerting = new boolean[roads.size()];
    }

    void update(double dt, double now) {
        for (Road road : roads) {
            if (road.isExit()) continue;
            int i = road.id;
            queueShare[i] += (measure(road) - queueShare[i]) * dt / SMOOTHING_SECONDS;
            CongestionLevel level = level(road);
            if (level.compareTo(CongestionLevel.GO_SLOW) >= 0) {
                congestedFor[i] += dt;
                congestedSeconds[i] += dt;
                if (!alerting[i] && congestedFor[i] >= SECONDS_BEFORE_ALERT) {
                    alerting[i] = true;
                    alerts.add(new Alert(now, road));
                }
            } else {
                congestedFor[i] = 0;
                if (level == CongestionLevel.FREE) alerting[i] = false;
            }
        }
    }

    private static double measure(Road road) {
        double worst = 0;
        for (List<Vehicle> lane : road.lanes) {
            double slow = 0;
            for (Vehicle v : lane) {
                if (v.speed < SLOW_SHARE * road.type.speedLimit) slow += v.type.length + 2;
            }
            worst = Math.max(worst, slow / road.length);
        }
        return Math.min(1, worst);
    }

    CongestionLevel level(Road road) {
        return CongestionLevel.of(queueShare[road.id]);
    }

    boolean isAlerting(Road road) {
        return alerting[road.id];
    }

    double congestedSeconds(Road road) {
        return congestedSeconds[road.id];
    }

    double totalCongestedSeconds() {
        double total = 0;
        for (double seconds : congestedSeconds) total += seconds;
        return total;
    }
}

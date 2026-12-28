package lagostraffic;

import java.util.ArrayList;
import java.util.List;

/** Collects measurements while a simulation runs. */
final class Statistics {
    int started;
    private final List<Tally> finished = new ArrayList<>();
    private double queueSum;
    private int maxQueue;
    private int samples;

    private record Tally(VehicleType type, double delay, double travel) {
    }

    void sample(int queue) {
        queueSum += queue;
        maxQueue = Math.max(maxQueue, queue);
        samples++;
    }

    void finish(Vehicle v, double now) {
        finished.add(new Tally(v.type, v.delay(now), now - v.startTime));
    }

    /**
     * Delay covers every trip that started, including those still stuck at the
     * end. Counting only finished trips would flatter a jammed network.
     */
    RunResult result(List<Vehicle> unfinished, CongestionMonitor congestion, double now) {
        double delay = 0, people = 0, personDelay = 0, travel = 0;
        double emergencyDelay = 0;
        int emergencies = 0;
        List<Tally> all = new ArrayList<>(finished);
        for (Vehicle v : unfinished) {
            all.add(new Tally(v.type, v.delay(now), now - v.startTime));
        }
        for (Tally t : all) {
            delay += t.delay;
            people += t.type.people;
            personDelay += t.delay * t.type.people;
            if (t.type.isEmergency()) {
                emergencies++;
                emergencyDelay += t.delay;
            }
        }
        for (Tally t : finished) travel += t.travel;
        return new RunResult(started, finished.size(),
            divide(delay, all.size()), divide(personDelay, people),
            divide(travel, finished.size()), divide(queueSum, samples), maxQueue,
            congestion.totalCongestedSeconds() / 60, congestion.alerts.size(),
            emergencies, divide(emergencyDelay, emergencies));
    }

    private static double divide(double total, double count) {
        return count == 0 ? 0 : total / count;
    }
}

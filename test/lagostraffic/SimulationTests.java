package lagostraffic;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;

/** Plain-Java tests, so no extra libraries are needed. Exits with 1 if any fail. */
public final class SimulationTests {
    private interface Test {
        void run();
    }

    private static int failures;

    private SimulationTests() {
    }

    public static void main(String[] args) {
        test("same seed gives the same result", SimulationTests::sameSeedSameResult);
        test("vehicles never overlap", SimulationTests::vehiclesNeverOverlap);
        test("nobody enters a junction on red", SimulationTests::nobodyRunsRed);
        test("every vehicle is accounted for", SimulationTests::vehiclesAreConserved);
        test("green always ends with yellow then all-red", SimulationTests::lightsChangeSafely);
        test("fixed timer ignores traffic", SimulationTests::fixedTimerKeepsItsCycle);
        test("adaptive light follows the traffic", SimulationTests::adaptiveFollowsDemand);
        test("adaptive light never starves a road", SimulationTests::adaptiveNeverStarves);
        test("congestion is detected when a road is blocked", SimulationTests::detectsCongestion);
        test("light traffic raises no congestion alert", SimulationTests::noFalseAlerts);
        test("emergency vehicle is given green", SimulationTests::emergencyGetsGreen);
        test("priority cuts emergency delay", SimulationTests::priorityCutsEmergencyDelay);
        System.out.println(failures == 0 ? "All tests passed" : failures + " test(s) failed");
        if (failures > 0) System.exit(1);
    }

    private static void test(String name, Test test) {
        try {
            test.run();
            System.out.println("PASS  " + name);
        } catch (RuntimeException | AssertionError e) {
            failures++;
            System.out.println("FAIL  " + name + ": " + e);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static Simulation simulation(Scenario scenario, ControlMode mode, double duration) {
        return new Simulation(scenario, Simulation.generateTrips(scenario, 7, duration), mode.create());
    }

    /** A car going straight across the map from the Ikeja side, along the middle row. */
    private static Trip straightTrip(double time, VehicleType type) {
        RoadNetwork network = new RoadNetwork();
        List<Integer> ids = new ArrayList<>();
        ids.add(network.grid[1][0].incoming.get(Direction.EAST).id);
        for (int c = 0; c < RoadNetwork.COLUMNS; c++) {
            ids.add(network.grid[1][c].outgoing.get(Direction.EAST).id);
        }
        return new Trip(time, type, ids, 1);
    }

    /** A car going straight down the first column. */
    private static Trip crossTrip(double time) {
        RoadNetwork network = new RoadNetwork();
        List<Integer> ids = new ArrayList<>();
        ids.add(network.grid[0][0].incoming.get(Direction.SOUTH).id);
        for (int r = 0; r < RoadNetwork.ROWS; r++) {
            ids.add(network.grid[r][0].outgoing.get(Direction.SOUTH).id);
        }
        return new Trip(time, VehicleType.CAR, ids, 1);
    }

    private static void sameSeedSameResult() {
        RunResult first = null;
        for (int i = 0; i < 2; i++) {
            Simulation s = simulation(Scenario.MORNING_RUSH, ControlMode.ADAPTIVE_PRIORITY, 600);
            s.runUntil(600);
            if (first == null) first = s.result();
            else check(first.equals(s.result()), "results differ");
        }
    }

    private static void vehiclesNeverOverlap() {
        for (ControlMode mode : ControlMode.values()) {
            Simulation s = simulation(Scenario.MORNING_RUSH, mode, 1500);
            while (s.time() < 1500) {
                s.step();
                for (Road road : s.network.roads) {
                    for (List<Vehicle> lane : road.lanes) {
                        for (int i = 1; i < lane.size(); i++) {
                            check(lane.get(i).position <= lane.get(i - 1).rear(),
                                "overlap on " + road.name + " at " + s.time());
                        }
                    }
                }
            }
        }
    }

    private static void nobodyRunsRed() {
        Simulation s = simulation(Scenario.MORNING_RUSH, ControlMode.ADAPTIVE_PRIORITY, 900);
        int crossings = 0;
        while (s.time() < 900) {
            List<Vehicle> before = s.activeVehicles();
            int[] legs = before.stream().mapToInt(v -> v.routeIndex).toArray();
            s.step();
            for (int i = 0; i < legs.length; i++) {
                Vehicle v = before.get(i);
                if (v.routeIndex == legs[i]) continue;
                crossings++;
                Road old = v.previousRoad;
                TrafficSignal signal = old.to.signal;
                check(signal.state() != TrafficSignal.State.ALL_RED, "crossed during all-red");
                check(signal.phase() == Phase.of(old.heading, v.movementAt(legs[i])), "crossed on red");
            }
        }
        check(crossings > 500, "too few crossings to be a useful test: " + crossings);
    }

    private static void vehiclesAreConserved() {
        Simulation s = simulation(Scenario.EVENING_RUSH, ControlMode.FIXED, 900);
        s.runUntil(900);
        RunResult r = s.result();
        int present = s.activeVehicles().size() + s.waitingOutside();
        check(r.started() == r.completed() + present,
            r.started() + " started, " + r.completed() + " finished, " + present + " present");
    }

    private static void lightsChangeSafely() {
        for (ControlMode mode : ControlMode.values()) {
            Simulation s = simulation(Scenario.MORNING_RUSH, mode, 900);
            TrafficSignal signal = s.network.grid[1][1].signal;
            TrafficSignal.State state = signal.state();
            Phase phase = signal.phase();
            int changes = 0;
            while (s.time() < 900) {
                s.step();
                TrafficSignal.State now = signal.state();
                if (now != state) {
                    int expected = (state.ordinal() + 1) % 3;
                    check(now.ordinal() == expected, state + " went straight to " + now);
                    changes++;
                }
                if (signal.phase() != phase) {
                    check(state == TrafficSignal.State.ALL_RED, "phase changed without all-red");
                }
                state = now;
                phase = signal.phase();
            }
            check(changes > 10, "light hardly changed");
        }
    }

    private static List<Double> greenStarts(Simulation s, double duration) {
        TrafficSignal signal = s.network.grid[1][1].signal;
        List<Double> starts = new ArrayList<>();
        TrafficSignal.State state = signal.state();
        while (s.time() < duration) {
            s.step();
            if (signal.state() == TrafficSignal.State.GREEN && state != TrafficSignal.State.GREEN) {
                starts.add(s.time());
            }
            state = signal.state();
        }
        return starts;
    }

    private static void fixedTimerKeepsItsCycle() {
        List<Double> busy = greenStarts(simulation(Scenario.MORNING_RUSH, ControlMode.FIXED, 900), 900);
        List<Double> empty = greenStarts(
            new Simulation(Scenario.OFF_PEAK, List.of(), ControlMode.FIXED.create()), 900);
        check(busy.equals(empty), "timing changed with traffic");
        // The first change is a warm-up, because the offset starts this junction mid-cycle.
        check(busy.size() > 12, "too few cycles to check");
        for (int i = 1; i + 4 < busy.size(); i++) {
            double cycle = busy.get(i + 4) - busy.get(i);
            check(Math.abs(cycle - FixedTimeController.DEFAULT_PLAN.cycle()) < 0.01, "cycle was " + cycle);
        }
    }

    private static void adaptiveFollowsDemand() {
        List<Trip> trips = new ArrayList<>();
        for (int i = 0; i < 40; i++) trips.add(crossTrip(i * 4));
        Simulation s = new Simulation(Scenario.OFF_PEAK, trips, ControlMode.ADAPTIVE.create());
        s.runUntil(120);
        check(s.network.grid[0][0].signal.phase() == Phase.CROSS_THROUGH, "busy road did not get green");
        check(s.network.grid[0][3].signal.phase() == Phase.MAIN_THROUGH, "empty junction changed");
    }

    private static void adaptiveNeverStarves() {
        // One car on the side road against a constant stream on the main road.
        List<Trip> trips = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            trips.add(straightTrip(i * 2, VehicleType.CAR));
            if (i == 10) trips.add(crossTrip(20));
        }
        Simulation s = new Simulation(Scenario.OFF_PEAK, trips, ControlMode.ADAPTIVE.create());
        TrafficSignal signal = s.network.grid[1][0].signal;
        double served = -1;
        while (s.time() < 400 && served < 0) {
            s.step();
            if (signal.phase() == Phase.CROSS_THROUGH) served = s.time();
        }
        check(served > 0 && served < 60 + 2 * AdaptiveController.MAX_RED, "side road served at " + served);
    }

    private static void detectsCongestion() {
        List<Trip> trips = new ArrayList<>();
        for (int i = 0; i < 200; i++) trips.add(crossTrip(i * 2));
        // A light that never leaves the main road blocks the side road.
        Simulation s = new Simulation(Scenario.OFF_PEAK, trips, (junction, now) -> { });
        s.runUntil(300);
        Road blocked = s.network.grid[0][0].incoming.get(Direction.SOUTH);
        check(s.congestion.isAlerting(blocked), "no alert on the blocked road");
        check(s.congestion.level(blocked) == CongestionLevel.GRIDLOCK,
            "level was " + s.congestion.level(blocked));
        check(s.congestion.alerts.size() == 1, "alerts: " + s.congestion.alerts.size());
    }

    private static void noFalseAlerts() {
        Simulation s = simulation(Scenario.OFF_PEAK, ControlMode.ADAPTIVE, 900);
        s.runUntil(900);
        check(s.congestion.alerts.isEmpty(), "alerts: " + s.congestion.alerts.size());
    }

    private static void emergencyGetsGreen() {
        // The side road is busy, so without priority it would hold the green.
        List<Trip> trips = new ArrayList<>();
        for (int i = 0; i < 60; i++) trips.add(crossTrip(i * 2));
        trips.add(straightTrip(60, VehicleType.AMBULANCE));
        trips.sort((a, b) -> Double.compare(a.startTime(), b.startTime()));
        Simulation s = new Simulation(Scenario.OFF_PEAK, trips, ControlMode.ADAPTIVE_PRIORITY.create());
        s.runUntil(59);
        TrafficSignal signal = s.network.grid[1][0].signal;
        check(signal.phase() == Phase.CROSS_THROUGH, "test setup: side road should have green");
        s.runUntil(72);
        check(signal.phase() == Phase.MAIN_THROUGH, "ambulance was not given green");
    }

    private static void priorityCutsEmergencyDelay() {
        double without = emergencyDelay(ControlMode.ADAPTIVE);
        double with = emergencyDelay(ControlMode.ADAPTIVE_PRIORITY);
        check(with < without / 2, "delay " + with + " s with priority, " + without + " s without");
    }

    private static double emergencyDelay(ControlMode mode) {
        return LongStream.rangeClosed(1, 4).parallel().mapToDouble(seed -> {
            List<Trip> trips = Simulation.generateTrips(Scenario.MORNING_RUSH, seed, 1500);
            Simulation s = new Simulation(Scenario.MORNING_RUSH, trips, mode.create());
            s.runUntil(1500);
            return s.result().emergencyDelay();
        }).average().orElseThrow();
    }
}

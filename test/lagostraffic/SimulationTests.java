package lagostraffic;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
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
        test("the city never locks up for good", SimulationTests::networkAlwaysDrains);
        test("flyover skips the traffic lights", SimulationTests::flyoverSkipsTheLights);
        test("traffic merges where the flyover comes down", SimulationTests::mergingTrafficFlows);
        test("drivers choose different routes", SimulationTests::driversChooseDifferentRoutes);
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

    /** A vehicle going straight along the top expressway from the Ikeja side. */
    private static Trip straightTrip(double time, VehicleType type) {
        return new Trip(time, type, straightOn(new RoadNetwork().grid[0][0], Direction.EAST), 1);
    }

    /** A car going straight down the street through Gbagada, the second junction. */
    private static Trip crossTrip(double time) {
        return new Trip(time, VehicleType.CAR, straightOn(new RoadNetwork().grid[0][1], Direction.SOUTH), 1);
    }

    /** Road ids from the edge of the map straight through a junction to the far edge. */
    private static List<Integer> straightOn(Junction first, Direction direction) {
        List<Integer> ids = new ArrayList<>();
        Road road = first.arriving(direction);
        while (road != null) {
            ids.add(road.id);
            road = road.isExit() ? null : road.to.leaving(road.endHeading);
        }
        return ids;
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
                if (!old.to.isSignalled()) continue;
                TrafficSignal signal = old.to.signal;
                check(signal.state() != TrafficSignal.State.ALL_RED, "crossed during all-red");
                check(signal.phase() == Phase.of(old.endHeading, v.movementAt(legs[i])), "crossed on red");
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
        check(s.network.grid[0][1].signal.phase() == Phase.CROSS_THROUGH, "busy road did not get green");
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
        TrafficSignal signal = s.network.grid[0][1].signal;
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
        Road blocked = s.network.grid[0][1].arriving(Direction.SOUTH);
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
        check(s.network.grid[0][1].signal.phase() == Phase.CROSS_THROUGH,
            "test setup: side road should have green");
        s.runUntil(150);
        double delay = s.result().emergencyDelay();
        check(delay < 15, "ambulance was held up for " + delay + " s");
    }

    private static void networkAlwaysDrains() {
        // Stop adding traffic after an hour; every vehicle must still get home.
        ControlMode[] modes = ControlMode.values();
        List<String> stuck = IntStream.range(0, modes.length * 12).parallel().mapToObj(i -> {
            Scenario scenario = i % 2 == 0 ? Scenario.MORNING_RUSH : Scenario.EVENING_RUSH;
            int seed = 1 + i % 12 / 2;
            List<Trip> trips = Simulation.generateTrips(scenario, seed, 3600);
            Simulation s = new Simulation(scenario, trips, modes[i / 12].create());
            s.runUntil(9000);
            int left = s.result().started() - s.result().completed();
            return left == 0 ? "" : modes[i / 12] + ", " + scenario + ", seed " + seed + ": " + left + " stuck";
        }).filter(message -> !message.isEmpty()).toList();
        check(stuck.isEmpty(), String.join("; ", stuck));
    }

    private static void flyoverSkipsTheLights() {
        // The lights never change, and the flyover does not depend on them.
        RoadNetwork map = new RoadNetwork();
        Road flyover = map.roads.stream()
            .filter(road -> road.type == RoadType.FLYOVER && road.heading == Direction.EAST)
            .findFirst().orElseThrow();
        Road approach = flyover.from.arriving(Direction.EAST);
        check(flyover.to.leaving(Direction.EAST).to == map.grid[1][3], "flyover comes down in the wrong place");
        List<Integer> over = List.of(map.grid[1][0].arriving(Direction.EAST).id, approach.id, flyover.id,
            flyover.to.leaving(Direction.EAST).id, map.grid[1][3].leaving(Direction.EAST).id);
        Simulation s = new Simulation(Scenario.OFF_PEAK, List.of(new Trip(0, VehicleType.CAR, over, 1)),
            (junction, now) -> { });
        s.runUntil(200);
        check(s.result().completed() == 1, "car did not finish");
        check(s.result().delay() < 20, "car was delayed " + s.result().delay() + " s");
    }

    private static void mergingTrafficFlows() {
        // Two steady streams join where the flyover comes down.
        RoadNetwork map = new RoadNetwork();
        Road flyover = map.roads.stream()
            .filter(road -> road.type == RoadType.FLYOVER && road.heading == Direction.EAST)
            .findFirst().orElseThrow();
        List<Integer> under = straightOn(map.grid[1][0], Direction.EAST);
        List<Integer> over = List.of(under.get(0), under.get(1), flyover.id,
            under.get(under.size() - 2), under.get(under.size() - 1));
        List<Trip> trips = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            trips.add(new Trip(i * 3, VehicleType.CAR, i % 2 == 0 ? over : under, i));
        }
        Simulation s = new Simulation(Scenario.OFF_PEAK, trips, (junction, now) -> { });
        s.runUntil(500);
        check(s.result().completed() == 100, "only " + s.result().completed() + " of 100 got through");
    }

    private static void driversChooseDifferentRoutes() {
        RoadNetwork map = new RoadNetwork();
        int start = map.grid[1][0].arriving(Direction.EAST).id;
        int end = map.grid[1][3].leaving(Direction.EAST).id;
        Set<List<Integer>> routes = new HashSet<>();
        Set<RoadType> used = EnumSet.noneOf(RoadType.class);
        for (Trip trip : Simulation.generateTrips(Scenario.MORNING_RUSH, 7, 3600)) {
            List<Integer> ids = trip.roadIds();
            for (int i = 0; i < ids.size(); i++) {
                Road road = map.roads.get(ids.get(i));
                used.add(road.type);
                if (i > 0) check(map.roads.get(ids.get(i - 1)).to == road.from, "route has a gap");
            }
            if (ids.get(0) == start && ids.get(ids.size() - 1) == end) routes.add(ids);
        }
        check(used.size() == RoadType.values().length, "roads used: " + used);
        check(routes.size() >= 3, "only " + routes.size() + " routes from Maryland to Ebute Metta");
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

package lagostraffic;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.Deque;
import java.util.Map;
import java.util.Random;

/** Runs one road network under one signal controller, in quarter-second steps. */
final class Simulation {
    static final double STEP = 0.25;
    private static final int STEPS_PER_SECOND = 4;

    private static final double MIN_GAP = 2;
    private static final double HEADWAY = 1.2;
    private static final double COMFORT_BRAKING = 2.5;
    private static final double HARD_BRAKING = 8;
    /** How far back in the outside queue a vehicle can still reach a free lane. */
    private static final int ENTRY_LOOKAHEAD = 30;
    /** Speed for turning a corner, in metres per second. */
    private static final double TURNING_SPEED = 8;
    /** How long a driver waits behind a full road before going another way. */
    private static final double PATIENCE_SECONDS = 90;
    private static final double DANFO_PICKUP_CHANCE = 0.25;

    final RoadNetwork network = new RoadNetwork();
    final CongestionMonitor congestion = new CongestionMonitor(network);
    private final SignalController controller;
    private final Deque<Trip> trips;
    /** Vehicles waiting outside the map because the entry road is full. */
    private final Map<Road, List<Vehicle>> waiting = new LinkedHashMap<>();
    private final Statistics statistics = new Statistics();
    private long steps;

    Simulation(Scenario scenario, List<Trip> trips, SignalController controller) {
        this.controller = controller;
        this.trips = new ArrayDeque<>(trips);
        scenario.applyConditions(network);
        for (Road entry : network.entries) waiting.put(entry, new ArrayList<>());
    }

    static List<Trip> generateTrips(Scenario scenario, long seed, double duration) {
        return new DemandGenerator(new RoadNetwork(), scenario, seed).generate(duration);
    }

    double time() {
        return steps * STEP;
    }

    void runUntil(double endTime) {
        while (time() < endTime) step();
    }

    void step() {
        steps++;
        double now = time();
        while (!trips.isEmpty() && trips.peek().startTime() <= now) add(trips.poll());
        waiting.forEach(this::admit);

        for (Junction junction : network.junctions) {
            junction.signal.tick(STEP, now);
            controller.control(junction, now);
        }
        for (Road road : network.roads) {
            for (List<Vehicle> lane : road.lanes) moveLane(road, lane);
        }
        if (steps % STEPS_PER_SECOND == 0) {
            congestion.update(1, now);
            statistics.sample(queuing());
        }
    }

    /** Starts a trip now. Also used by the window to send an extra ambulance. */
    void add(Trip trip) {
        List<Road> route = new ArrayList<>();
        for (int id : trip.roadIds()) route.add(network.roads.get(id));
        double[] position = new double[route.size()];
        double[] seconds = new double[route.size()];
        Random random = new Random(trip.seed());
        for (int i = 0; i < position.length; i++) {
            boolean stops = random.nextDouble() < DANFO_PICKUP_CHANCE
                && trip.type() == VehicleType.DANFO && route.get(i).type.allowsPickups();
            position[i] = stops ? route.get(i).length * (0.35 + 0.35 * random.nextDouble()) : -1;
            seconds[i] = 6 + 10 * random.nextDouble();
        }
        Vehicle vehicle = new Vehicle(trip.type(), trip.startTime(), random.nextInt(1000), route, position, seconds);
        List<Vehicle> queue = waiting.get(route.get(0));
        if (trip.type().isEmergency()) queue.add(0, vehicle);
        else queue.add(vehicle);
        statistics.started++;
    }

    private void admit(Road entry, List<Vehicle> queue) {
        boolean[] blocked = new boolean[entry.lanes.size()];
        int seen = 0;
        for (Iterator<Vehicle> it = queue.iterator(); it.hasNext() && seen < ENTRY_LOOKAHEAD; seen++) {
            Vehicle v = it.next();
            int lane = entry.laneFor(v, 0);
            if (blocked[lane]) continue;
            blocked[lane] = true;
            Vehicle last = entry.lastIn(lane);
            if (last != null && last.rear() < MIN_GAP) continue;
            v.lane = lane;
            v.position = 0;
            v.speed = desiredSpeed(v, entry);
            if (last != null) v.speed = Math.min(v.speed, last.speed);
            entry.lanes.get(lane).add(v);
            it.remove();
        }
    }

    private void moveLane(Road road, List<Vehicle> lane) {
        int i = 0;
        while (i < lane.size()) {
            Vehicle v = lane.get(i);
            if (v.lastStep == steps) {
                i++;
                continue;
            }
            v.lastStep = steps;
            boolean left = i == 0 ? moveFirst(v, road) : follow(v, road, lane.get(i - 1));
            if (left) lane.remove(i);
            else i++;
        }
    }

    private boolean follow(Vehicle v, Road road, Vehicle leader) {
        double limit = leader.rear() - 0.5;
        advance(v, road, leader.rear() - v.position, leader.speed, limit);
        return false;
    }

    /** Moves the first vehicle in a lane. Returns true if it left the road. */
    private boolean moveFirst(Vehicle v, Road road) {
        if (road.isExit()) {
            advance(v, road, Double.MAX_VALUE, 0, Double.MAX_VALUE);
            if (v.position < road.length) return false;
            statistics.finish(v, time());
            return true;
        }
        double toLine = road.length - v.position;
        Road next = v.nextRoad();
        int nextLane = next.laneFor(v, v.routeIndex + 1);
        Vehicle ahead = next.lastIn(nextLane);
        if (v.speed < 0.5 && toLine < 5 && !hasRoom(v, road.to, ahead)) {
            v.blockedSeconds += STEP;
            if (v.blockedSeconds >= PATIENCE_SECONDS) goAnotherWay(v, road);
        } else {
            v.blockedSeconds = 0;
        }
        if (v.nextRoad() != next || !mayEnter(v, road, toLine, ahead)) {
            advance(v, road, toLine + 1, 0, road.length - 0.1);
            return false;
        }
        double gap = Double.MAX_VALUE;
        double leaderSpeed = 0;
        double limit = Double.MAX_VALUE;
        if (ahead != null) {
            double aheadRear = road.length + Road.JUNCTION_SIZE + ahead.rear();
            gap = aheadRear - v.position;
            leaderSpeed = ahead.speed;
            limit = aheadRear - 0.5;
        }
        Vehicle merging = road.to.isSignalled() ? null : mergingAhead(road, toLine, next, nextLane);
        if (merging != null) {
            double mergingGap = toLine - (merging.road().length - merging.rear());
            if (mergingGap < gap) {
                gap = mergingGap;
                leaderSpeed = merging.speed;
            }
        }
        advance(v, road, gap, leaderSpeed, limit);
        if (v.position < road.length) return false;

        v.previousRoad = road;
        v.previousLane = v.lane;
        v.position -= road.length + Road.JUNCTION_SIZE;
        v.routeIndex++;
        v.lane = nextLane;
        next.lanes.get(nextLane).add(v);
        return true;
    }

    private static boolean mayEnter(Vehicle v, Road road, double toLine, Vehicle ahead) {
        if (!hasRoom(v, road.to, ahead)) return false;
        return !road.to.isSignalled()
            || road.to.signal.allows(Phase.of(road.endHeading, v.movement()), toLine, v.speed);
    }

    private static boolean hasRoom(Vehicle v, Junction junction, Vehicle ahead) {
        if (junction.isSignalled()) return junctionWillClear(v, ahead);
        return ahead == null || ahead.rear() > -Road.JUNCTION_SIZE + 1;
    }

    /**
     * Turns a stuck driver onto the quickest other road that has room. Without
     * this, a ring of full roads could block itself for ever.
     */
    private void goAnotherWay(Vehicle v, Road road) {
        v.blockedSeconds = 0;
        Road destination = v.route.get(v.route.size() - 1);
        double[] cost = new double[network.roads.size()];
        for (Road r : network.roads) cost[r.id] = RouteFinder.expectedSeconds(r);
        List<Road> chosen = null;
        double chosenCost = Double.MAX_VALUE;
        for (Road option : road.to.outgoing) {
            if (option == v.nextRoad() || RouteFinder.isUTurn(road, option)) continue;
            if (option.isExit() && option != destination) continue;
            List<Road> way = RouteFinder.find(network, option, destination, cost);
            if (way.isEmpty()) continue;
            double total = 0;
            for (Road r : way) total += cost[r.id];
            if (total < chosenCost && hasRoomFor(v, road, option)) {
                chosen = way;
                chosenCost = total;
            }
        }
        if (chosen != null) v.divert(chosen);
    }

    /** Checks every lane, because the lane is not chosen until the vehicle arrives. */
    private static boolean hasRoomFor(Vehicle v, Road road, Road option) {
        for (int lane = 0; lane < option.lanes.size(); lane++) {
            if (!hasRoom(v, road.to, option.lastIn(lane))) return false;
        }
        return true;
    }

    /**
     * Where a flyover comes down, traffic joins like a zip: a driver follows
     * whoever on the other road is nearer the join and wants the same lane.
     */
    private static Vehicle mergingAhead(Road road, double toLine, Road next, int nextLane) {
        Vehicle nearest = null;
        double nearestDistance = -1;
        for (Road other : road.to.incoming) {
            if (other == road) continue;
            for (List<Vehicle> lane : other.lanes) {
                if (lane.isEmpty()) continue;
                Vehicle v = lane.get(0);
                double distance = other.length - v.position;
                boolean first = distance < toLine || distance == toLine && other.id < road.id;
                if (first && distance > nearestDistance && v.nextRoad() == next
                        && next.laneFor(v, v.routeIndex + 1) == nextLane) {
                    nearest = v;
                    nearestDistance = distance;
                }
            }
        }
        return nearest;
    }

    /** Drivers do not enter the junction unless they can expect to get out of it. */
    private static boolean junctionWillClear(Vehicle v, Vehicle ahead) {
        if (ahead == null || ahead.rear() >= v.type.length + 1) return true;
        return ahead.speed > 3 && ahead.rear() > -Road.JUNCTION_SIZE + 1;
    }

    private static double desiredSpeed(Vehicle v, Road road) {
        return road.type.speedLimit * v.type.speedFactor * road.speedFactor;
    }

    /**
     * Car-following using the Intelligent Driver Model: accelerate towards the
     * desired speed, and brake according to the gap and closing speed.
     */
    private void advance(Vehicle v, Road road, double gap, double leaderSpeed, double limit) {
        int leg = v.routeIndex;
        double stopAt = v.lane == 0 ? v.pickupPosition[leg] : -1;
        if (stopAt >= 0) {
            double toStop = stopAt - v.position;
            if (toStop < 1.5 && v.speed < 0.5) {
                v.pickupSeconds[leg] -= STEP;
                if (v.pickupSeconds[leg] <= 0) v.pickupPosition[leg] = -1;
            }
            if (toStop + 1 < gap) {
                gap = toStop + 1;
                leaderSpeed = 0;
            }
        }

        double a = v.type.acceleration;
        double desired = desiredSpeed(v, road);
        Movement movement = v.movement();
        if (movement == Movement.LEFT || movement == Movement.RIGHT) {
            // Slow down in time for the corner.
            double toCorner = Math.max(0, road.length - v.position);
            desired = Math.min(desired, Math.sqrt(TURNING_SPEED * TURNING_SPEED + COMFORT_BRAKING * toCorner));
        }
        double wantedGap = MIN_GAP + Math.max(0, v.speed * HEADWAY
            + v.speed * (v.speed - leaderSpeed) / (2 * Math.sqrt(a * COMFORT_BRAKING)));
        double closeness = wantedGap / Math.max(gap, 0.1);
        double speedShare = (v.speed / desired) * (v.speed / desired);
        double freeRoad = Math.max(-COMFORT_BRAKING, a * (1 - speedShare * speedShare));
        double acceleration = Math.max(-HARD_BRAKING, freeRoad - a * closeness * closeness);

        double speed = Math.max(0, v.speed + acceleration * STEP);
        double target = Math.max(v.position, Math.min(limit, v.position + speed * STEP));
        double moved = target - v.position;
        v.speed = moved / STEP;
        v.position = target;
        v.freeSeconds += moved / (road.type.speedLimit * v.type.speedFactor);
    }

    List<Vehicle> activeVehicles() {
        List<Vehicle> all = new ArrayList<>();
        for (Road road : network.roads) road.lanes.forEach(all::addAll);
        return all;
    }

    /** Vehicles standing still, including those waiting to enter the map. */
    int queuing() {
        int count = waitingOutside();
        for (Road road : network.roads) {
            for (List<Vehicle> lane : road.lanes) {
                for (Vehicle v : lane) {
                    if (v.speed < 1) count++;
                }
            }
        }
        return count;
    }

    int waitingOutside() {
        int count = 0;
        for (Collection<Vehicle> queue : waiting.values()) count += queue.size();
        return count;
    }

    RunResult result() {
        List<Vehicle> unfinished = activeVehicles();
        waiting.values().forEach(unfinished::addAll);
        return statistics.result(unfinished, congestion, time());
    }
}

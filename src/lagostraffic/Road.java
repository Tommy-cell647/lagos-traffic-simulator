package lagostraffic;

import java.util.ArrayList;
import java.util.List;

/**
 * A one-way, three-lane road. Lane 0 (kerb side) carries straight and right
 * traffic, lane 1 straight only, lane 2 left turns only.
 *
 * Positions run from 0 to LENGTH at the stop line. A vehicle that has just left
 * the previous junction starts at -JUNCTION_SIZE while it crosses the box.
 */
final class Road {
    static final int LANES = 3;
    static final double LENGTH = 240;
    static final double JUNCTION_SIZE = 26;
    /** 50 km/h in metres per second. */
    static final double SPEED_LIMIT = 13.9;

    final int id;
    final String name;
    /** Null when the road starts at the edge of the map. */
    final Junction from;
    /** Null when the road leaves the map. */
    final Junction to;
    final Direction heading;
    /** Vehicles in each lane, front vehicle first. */
    final List<List<Vehicle>> lanes = new ArrayList<>();

    /** Below 1 when rain or flooding slows the road. */
    double speedFactor = 1;

    Road(int id, String name, Junction from, Junction to, Direction heading) {
        this.id = id;
        this.name = name;
        this.from = from;
        this.to = to;
        this.heading = heading;
        for (int i = 0; i < LANES; i++) lanes.add(new ArrayList<>());
    }

    boolean isExit() {
        return to == null;
    }

    Vehicle lastIn(int lane) {
        List<Vehicle> vehicles = lanes.get(lane);
        return vehicles.isEmpty() ? null : vehicles.get(vehicles.size() - 1);
    }

    /** Free distance at the start of a lane. */
    double roomIn(int lane) {
        Vehicle last = lastIn(lane);
        return last == null ? LENGTH : last.rear();
    }

    /** The lane a vehicle should use here, given what it does at the far end. */
    int laneFor(Movement movement) {
        if (movement == Movement.LEFT) return 2;
        if (movement == Movement.RIGHT) return 0;
        int best = roomIn(1) >= roomIn(0) ? 1 : 0;
        if (movement == null && roomIn(2) > roomIn(best)) best = 2;
        return best;
    }

    int vehicleCount() {
        int count = 0;
        for (List<Vehicle> lane : lanes) count += lane.size();
        return count;
    }

    /** Share of the road surface occupied, 0 (empty) to about 1 (bumper to bumper). */
    double density() {
        double used = 0;
        for (List<Vehicle> lane : lanes) {
            for (Vehicle v : lane) used += v.type.length + 2;
        }
        return Math.min(1, used / (LANES * LENGTH));
    }
}

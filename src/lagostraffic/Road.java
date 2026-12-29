package lagostraffic;

import java.util.ArrayList;
import java.util.List;

/**
 * One direction of a road. Lane 0 is the kerb side. At a junction, the last
 * lane is for left turns only, and right turns are made from lane 0.
 *
 * Positions run from 0 to the road's length at the stop line. A vehicle that
 * has just left the previous junction starts at -JUNCTION_SIZE while it crosses.
 */
final class Road {
    static final double JUNCTION_SIZE = 26;

    final int id;
    final String name;
    final RoadType type;
    /** Null when the road starts at the edge of the map. */
    final Junction from;
    /** Null when the road leaves the map. */
    final Junction to;
    /** Direction of travel at the start and at the end; they differ on a curve. */
    final Direction heading;
    final Direction endHeading;
    final RoadPath path;
    final double length;
    /** Vehicles in each lane, front vehicle first. */
    final List<List<Vehicle>> lanes = new ArrayList<>();

    /** Below 1 when rain or flooding slows the road. */
    double speedFactor = 1;

    Road(int id, String name, RoadType type, Junction from, Junction to,
         Direction heading, Direction endHeading, RoadPath path) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.from = from;
        this.to = to;
        this.heading = heading;
        this.endHeading = endHeading;
        this.path = path;
        this.length = path.length();
        for (int i = 0; i < type.lanes; i++) lanes.add(new ArrayList<>());
    }

    boolean isExit() {
        return to == null;
    }

    Vehicle lastIn(int lane) {
        List<Vehicle> vehicles = lanes.get(lane);
        return vehicles.isEmpty() ? null : vehicles.get(vehicles.size() - 1);
    }

    /** The lane a vehicle should use here, where this road is the given leg of its route. */
    int laneFor(Vehicle v, int leg) {
        int last = lanes.size() - 1;
        Road next = v.roadAt(leg + 1);
        if (next == null) return emptiest(0, last);
        // The slip road onto a flyover leaves from the kerb lane.
        if (next.type == RoadType.FLYOVER) return 0;
        // Before a slip road, line up for the junction that follows it.
        Movement movement = to.isSignalled() ? v.movementAt(leg) : v.movementAt(leg + 1);
        if (movement == Movement.LEFT) return last;
        if (movement == Movement.RIGHT) return 0;
        return emptiest(0, to.isSignalled() ? last - 1 : last);
    }

    private int emptiest(int first, int last) {
        int best = first;
        for (int lane = first + 1; lane <= last; lane++) {
            if (roomIn(lane) > roomIn(best)) best = lane;
        }
        return best;
    }

    private double roomIn(int lane) {
        Vehicle vehicle = lastIn(lane);
        return vehicle == null ? length : vehicle.rear();
    }

    /** Share of the road surface occupied, 0 (empty) to about 1 (bumper to bumper). */
    double density() {
        double used = 0;
        for (List<Vehicle> lane : lanes) {
            for (Vehicle v : lane) used += v.type.length + 2;
        }
        return Math.min(1, used / (lanes.size() * length));
    }
}

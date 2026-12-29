package lagostraffic;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * A place where roads meet: either a crossroads with traffic lights, or the
 * point where a flyover's slip roads leave and join the road below.
 */
final class Junction {
    final String name;
    final Point2D centre;
    final int row;
    final int column;
    final List<Road> incoming = new ArrayList<>();
    final List<Road> outgoing = new ArrayList<>();
    /** Null at a slip road. */
    final TrafficSignal signal;

    Junction(String name, double x, double y, int row, int column, boolean signalled) {
        this.name = name;
        this.centre = new Point2D.Double(x, y);
        this.row = row;
        this.column = column;
        this.signal = signalled ? new TrafficSignal() : null;
    }

    boolean isSignalled() {
        return signal != null;
    }

    /** The surface road on which traffic arrives travelling in this direction. */
    Road arriving(Direction heading) {
        for (Road road : incoming) {
            if (road.endHeading == heading && road.type != RoadType.FLYOVER) return road;
        }
        throw new IllegalArgumentException("Nothing arrives " + heading + " at " + name);
    }

    /** The surface road on which traffic leaves travelling in this direction. */
    Road leaving(Direction heading) {
        for (Road road : outgoing) {
            if (road.heading == heading && road.type != RoadType.FLYOVER) return road;
        }
        throw new IllegalArgumentException("Nothing leaves " + heading + " from " + name);
    }
}

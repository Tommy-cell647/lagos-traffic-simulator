package lagostraffic;

import java.util.List;

/** A vehicle in the simulation. Position is the front bumper, in metres along its road. */
final class Vehicle {
    final VehicleType type;
    final double startTime;
    final List<Road> route;
    /** For each road on the route: where a danfo stops for passengers, or -1. */
    final double[] pickupPosition;
    final double[] pickupSeconds;

    /** The turn made at the end of each road on the route; null for the last one. */
    private final Movement[] movements;

    int routeIndex;
    int lane;
    double position;
    double speed;
    double distance;
    long lastStep = -1;

    /** Where it came from, so the turn through the junction can be drawn. */
    Road previousRoad;
    int previousLane;

    Vehicle(VehicleType type, double startTime, List<Road> route,
            double[] pickupPosition, double[] pickupSeconds) {
        this.type = type;
        this.startTime = startTime;
        this.route = route;
        this.pickupPosition = pickupPosition;
        this.pickupSeconds = pickupSeconds;
        movements = new Movement[route.size()];
        for (int i = 0; i + 1 < movements.length; i++) {
            movements[i] = Movement.between(route.get(i).heading, route.get(i + 1).heading);
        }
    }

    Road road() {
        return route.get(routeIndex);
    }

    Road nextRoad() {
        return routeIndex + 1 < route.size() ? route.get(routeIndex + 1) : null;
    }

    double rear() {
        return position - type.length;
    }

    /** Movement at the end of the road at the given route index, or null if the trip ends there. */
    Movement movementAt(int index) {
        return movements[index];
    }

    Movement movement() {
        return movementAt(routeIndex);
    }

    /** Seconds lost so far compared with driving the same distance on an empty road. */
    double delay(double now) {
        return Math.max(0, now - startTime - distance / (Road.SPEED_LIMIT * type.speedFactor));
    }
}

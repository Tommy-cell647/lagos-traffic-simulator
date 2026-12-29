package lagostraffic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A vehicle in the simulation. Position is the front bumper, in metres along its road. */
final class Vehicle {
    final VehicleType type;
    final double startTime;
    /** Picks the paint colour of a car. */
    final int paint;
    List<Road> route;
    /** For each road on the route: where a danfo stops for passengers, or -1. */
    double[] pickupPosition;
    double[] pickupSeconds;

    /** The turn made at the end of each road on the route; null for the last one. */
    private Movement[] movements;

    int routeIndex;
    int lane;
    double position;
    double speed;
    /** Seconds the distance covered so far would take on empty roads. */
    double freeSeconds;
    /** How long it has stood first in line with no room on the road ahead. */
    double blockedSeconds;
    long lastStep = -1;

    /** Where it came from, so the turn through the junction can be drawn. */
    Road previousRoad;
    int previousLane;

    Vehicle(VehicleType type, double startTime, int paint, List<Road> route,
            double[] pickupPosition, double[] pickupSeconds) {
        this.type = type;
        this.startTime = startTime;
        this.paint = paint;
        this.route = route;
        this.pickupPosition = pickupPosition;
        this.pickupSeconds = pickupSeconds;
        movements = movementsOn(route);
    }

    private static Movement[] movementsOn(List<Road> route) {
        Movement[] movements = new Movement[route.size()];
        for (int i = 0; i + 1 < movements.length; i++) {
            movements[i] = Movement.between(route.get(i).endHeading, route.get(i + 1).heading);
        }
        return movements;
    }

    /** Changes the rest of the route. The first new road is the one after the current road. */
    void divert(List<Road> newRoads) {
        List<Road> changed = new ArrayList<>(route.subList(0, routeIndex + 1));
        changed.addAll(newRoads);
        route = changed;
        movements = movementsOn(route);
        int oldLength = pickupPosition.length;
        pickupPosition = Arrays.copyOf(pickupPosition, route.size());
        pickupSeconds = Arrays.copyOf(pickupSeconds, route.size());
        // No passenger stops on roads that were not planned.
        Arrays.fill(pickupPosition, Math.min(routeIndex + 1, oldLength), route.size(), -1);
        blockedSeconds = 0;
    }

    Road road() {
        return route.get(routeIndex);
    }

    Road nextRoad() {
        return roadAt(routeIndex + 1);
    }

    /** The road at the given leg of the route, or null past the end. */
    Road roadAt(int leg) {
        return leg < route.size() ? route.get(leg) : null;
    }

    double rear() {
        return position - type.length;
    }

    /** Movement at the end of the road at the given route index, or null if the trip ends there. */
    Movement movementAt(int index) {
        return index < movements.length ? movements[index] : null;
    }

    Movement movement() {
        return movementAt(routeIndex);
    }

    /** Seconds lost so far compared with driving the same distance on an empty road. */
    double delay(double now) {
        return Math.max(0, now - startTime - freeSeconds);
    }
}

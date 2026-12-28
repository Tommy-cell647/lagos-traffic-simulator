package lagostraffic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** Builds the full list of trips for a run from a scenario and a random seed. */
final class DemandGenerator {
    private static final double SECONDS_BETWEEN_EMERGENCIES = 150;

    private final RoadNetwork network;
    private final Scenario scenario;
    private final Random random;

    DemandGenerator(RoadNetwork network, Scenario scenario, long seed) {
        this.network = network;
        this.scenario = scenario;
        this.random = new Random(seed);
    }

    List<Trip> generate(double duration) {
        List<Trip> trips = new ArrayList<>();
        for (Road entry : network.entries) {
            double flow = scenario.entryFlow[entry.heading.opposite().ordinal()];
            // The middle corridor (Ikorodu Road) is the busiest.
            if (entry.heading.isEastWest()) flow *= entry.to.row == 1 ? 1.3 : 0.85;
            double peakPerSecond = flow * 1.2 / 3600;
            double time = 0;
            while (true) {
                time += -Math.log(1 - random.nextDouble()) / peakPerSecond;
                if (time >= duration) break;
                // Demand rises to a peak half way through the run, then falls.
                double level = 0.6 + 0.6 * Math.sin(Math.PI * time / duration);
                if (random.nextDouble() * 1.2 < level) {
                    trips.add(new Trip(time, randomType(), route(entry), random.nextLong()));
                }
            }
        }
        double time = 60;
        while (time < duration) {
            trips.add(emergencyTrip(time));
            time += SECONDS_BETWEEN_EMERGENCIES * (0.5 + random.nextDouble());
        }
        trips.sort(Comparator.comparingDouble(Trip::startTime));
        return trips;
    }

    Trip emergencyTrip(double time) {
        VehicleType type = random.nextDouble() < 0.7 ? VehicleType.AMBULANCE : VehicleType.FIRE_ENGINE;
        Road entry = network.entries.get(random.nextInt(network.entries.size()));
        return new Trip(time, type, route(entry), random.nextLong());
    }

    private VehicleType randomType() {
        double r = random.nextDouble();
        if (r < 0.55) return VehicleType.CAR;
        if (r < 0.80) return VehicleType.DANFO;
        if (r < 0.90) return VehicleType.KEKE;
        if (r < 0.94) return VehicleType.BRT_BUS;
        return VehicleType.TRUCK;
    }

    /** Picks a destination, then a shortest path to it, preferring to keep straight. */
    private List<Integer> route(Road entry) {
        Road exit = pickExit(entry);
        List<Integer> ids = new ArrayList<>();
        ids.add(entry.id);
        Junction here = entry.to;
        Direction heading = entry.heading;
        while (here != exit.from) {
            Direction horizontal = exit.from.column > here.column ? Direction.EAST
                : exit.from.column < here.column ? Direction.WEST : null;
            Direction vertical = exit.from.row > here.row ? Direction.SOUTH
                : exit.from.row < here.row ? Direction.NORTH : null;
            Direction next;
            if (horizontal == null) next = vertical;
            else if (vertical == null) next = horizontal;
            else {
                boolean keepStraight = random.nextDouble() < 0.7;
                boolean goingHorizontal = heading.isEastWest();
                next = keepStraight == goingHorizontal ? horizontal : vertical;
            }
            Road road = here.outgoing.get(next);
            ids.add(road.id);
            here = road.to;
            heading = next;
        }
        ids.add(exit.id);
        return List.copyOf(ids);
    }

    private Road pickExit(Road entry) {
        double total = 0;
        for (Road exit : network.exits) total += weight(entry, exit);
        double pick = random.nextDouble() * total;
        Road chosen = null;
        for (Road exit : network.exits) {
            double w = weight(entry, exit);
            if (w == 0) continue;
            chosen = exit;
            pick -= w;
            if (pick < 0) break;
        }
        return chosen;
    }

    private double weight(Road entry, Road exit) {
        boolean uTurn = exit.from == entry.to && exit.heading == entry.heading.opposite();
        return uTurn ? 0 : scenario.exitWeight[exit.heading.ordinal()];
    }
}

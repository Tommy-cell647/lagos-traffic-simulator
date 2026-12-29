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
                    VehicleType type = randomType();
                    trips.add(new Trip(time, type, route(entry, type), random.nextLong()));
                }
            }
        }
        double time = 60;
        while (time < duration) {
            boolean ambulance = random.nextDouble() < 0.7;
            trips.add(emergencyTrip(time, ambulance ? VehicleType.AMBULANCE : VehicleType.FIRE_ENGINE));
            time += SECONDS_BETWEEN_EMERGENCIES * (0.5 + random.nextDouble());
        }
        trips.sort(Comparator.comparingDouble(Trip::startTime));
        return trips;
    }

    Trip emergencyTrip(double time, VehicleType type) {
        Road entry = network.entries.get(random.nextInt(network.entries.size()));
        return new Trip(time, type, route(entry, type), random.nextLong());
    }

    private VehicleType randomType() {
        double r = random.nextDouble();
        if (r < 0.55) return VehicleType.CAR;
        if (r < 0.80) return VehicleType.DANFO;
        if (r < 0.90) return VehicleType.KEKE;
        if (r < 0.94) return VehicleType.BRT_BUS;
        return VehicleType.TRUCK;
    }

    /**
     * Picks a destination, then the route this driver believes is quickest.
     * Each driver judges roads a little differently, so traffic between the
     * same two places spreads over main roads, streets, flyovers and the bridge.
     */
    private List<Integer> route(Road entry, VehicleType type) {
        Road exit = pickExit(entry);
        double[] cost = new double[network.roads.size()];
        for (Road road : network.roads) {
            cost[road.id] = RouteFinder.expectedSeconds(road) * reluctance(type, road.type)
                * (0.5 + random.nextDouble());
        }
        List<Road> roads = RouteFinder.find(network, entry, exit, cost);
        if (roads.isEmpty()) throw new IllegalStateException("No route to " + exit.name);
        return roads.stream().map(road -> road.id).toList();
    }

    /** Danfos keep to roads with passengers; kekes keep off fast and raised roads. */
    private static double reluctance(VehicleType vehicle, RoadType road) {
        boolean raised = road == RoadType.FLYOVER || road == RoadType.BRIDGE;
        if (vehicle == VehicleType.DANFO && raised) return 3;
        if (vehicle == VehicleType.KEKE && (raised || road == RoadType.EXPRESSWAY)) return 6;
        return 1;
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
        boolean uTurn = exit.from == entry.to && exit.heading == entry.endHeading.opposite();
        return uTurn ? 0 : scenario.exitWeight[exit.heading.ordinal()];
    }
}

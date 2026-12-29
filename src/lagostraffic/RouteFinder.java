package lagostraffic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Finds the cheapest route between two roads, using Dijkstra's algorithm. */
final class RouteFinder {
    private static final double EXPECTED_WAIT_AT_LIGHTS = 25;

    private RouteFinder() {
    }

    /** Seconds a driver would expect to spend on a road, including the lights at its end. */
    static double expectedSeconds(Road road) {
        double seconds = road.length / road.type.speedLimit;
        return road.to != null && road.to.isSignalled() ? seconds + EXPECTED_WAIT_AT_LIGHTS : seconds;
    }

    /** The roads from start to end, both included. Costs are indexed by road id. */
    static List<Road> find(RoadNetwork network, Road start, Road end, double[] cost) {
        int count = network.roads.size();
        double[] best = new double[count];
        Arrays.fill(best, Double.MAX_VALUE);
        Road[] cameFrom = new Road[count];
        boolean[] done = new boolean[count];
        best[start.id] = 0;
        Road here = start;
        while (here != end) {
            done[here.id] = true;
            if (!here.isExit()) {
                for (Road next : here.to.outgoing) {
                    double total = best[here.id] + cost[next.id];
                    if (!isUTurn(here, next) && total < best[next.id]) {
                        best[next.id] = total;
                        cameFrom[next.id] = here;
                    }
                }
            }
            here = null;
            for (Road road : network.roads) {
                if (!done[road.id] && best[road.id] < Double.MAX_VALUE
                        && (here == null || best[road.id] < best[here.id])) here = road;
            }
            if (here == null) return List.of();
        }
        List<Road> route = new ArrayList<>();
        for (Road road = end; road != null; road = cameFrom[road.id]) route.add(0, road);
        return route;
    }

    static boolean isUTurn(Road road, Road next) {
        return next.heading == road.endHeading.opposite();
    }
}

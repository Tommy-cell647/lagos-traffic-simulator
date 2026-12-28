package lagostraffic;

/**
 * Traffic patterns. Flows are vehicles per hour at each entry point on that
 * side of the map; exit weights set where the traffic is heading. These are
 * illustrative values, not measured Lagos counts.
 */
enum Scenario {
    MORNING_RUSH("Morning rush to the Island",
        new double[] {300, 330, 300, 900}, new double[] {1, 6, 1, 1}, 1.0, false),
    EVENING_RUSH("Evening rush to the Mainland",
        new double[] {300, 900, 300, 330}, new double[] {1, 1, 1, 6}, 1.0, false),
    RAIN_AND_FLOOD("Heavy rain, one road flooded",
        new double[] {250, 300, 250, 700}, new double[] {1, 5, 1, 1}, 0.75, true),
    OFF_PEAK("Off-peak",
        new double[] {200, 300, 200, 300}, new double[] {1, 1.5, 1, 1.5}, 1.0, false);

    final String label;
    /** Indexed by Direction ordinal of the side: north, east, south, west. */
    final double[] entryFlow;
    final double[] exitWeight;
    final double speedFactor;
    final boolean flooded;

    Scenario(String label, double[] entryFlow, double[] exitWeight, double speedFactor, boolean flooded) {
        this.label = label;
        this.entryFlow = entryFlow;
        this.exitWeight = exitWeight;
        this.speedFactor = speedFactor;
        this.flooded = flooded;
    }

    void applyConditions(RoadNetwork network) {
        for (Road road : network.roads) road.speedFactor = speedFactor;
        if (flooded) network.grid[1][1].outgoing.get(Direction.EAST).speedFactor = 0.3;
    }

    @Override
    public String toString() {
        return label;
    }
}

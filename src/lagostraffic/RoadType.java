package lagostraffic;

/** The kinds of road on the map. Lanes are for one direction of travel. */
enum RoadType {
    EXPRESSWAY("Expressway", 3, 80),
    MAIN_ROAD("Main road", 3, 50),
    STREET("Local street", 2, 40),
    FLYOVER("Flyover", 2, 70),
    BRIDGE("Lagoon bridge", 3, 80);

    final String label;
    final int lanes;
    /** Metres per second. */
    final double speedLimit;

    RoadType(String label, int lanes, double kilometresPerHour) {
        this.label = label;
        this.lanes = lanes;
        this.speedLimit = kilometresPerHour / 3.6;
    }

    /** Danfos pick up passengers on ordinary roads, not on fast or raised ones. */
    boolean allowsPickups() {
        return this == MAIN_ROAD || this == STREET;
    }
}

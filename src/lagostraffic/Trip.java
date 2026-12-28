package lagostraffic;

import java.util.List;

/**
 * One planned journey. Trips are generated before a run starts, so every
 * controller being compared faces exactly the same traffic.
 */
record Trip(double startTime, VehicleType type, List<Integer> roadIds, long seed) {
}

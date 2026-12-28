package lagostraffic;

/** Measurements from one run. Delays are average seconds per trip. */
record RunResult(int started, int completed, double delay, double personDelay, double travelTime,
                 double averageQueue, double maxQueue, double congestedRoadMinutes, double alerts,
                 int emergencies, double emergencyDelay) {
}

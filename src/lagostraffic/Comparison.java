package lagostraffic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.stream.IntStream;

/** Runs every control mode on identical traffic and reports the averages. */
final class Comparison {
    static final double DURATION = 3600;
    static final int RUNS = 10;

    /** One reported measurement. */
    record Metric(String label, boolean lowerIsBetter, ToDoubleFunction<RunResult> value) {
        double average(List<RunResult> runs) {
            return runs.stream().mapToDouble(value).average().orElse(0);
        }
    }

    static final List<Metric> METRICS = List.of(
        new Metric("Average delay per vehicle (s)", true, RunResult::delay),
        new Metric("Average delay per person (s)", true, RunResult::personDelay),
        new Metric("Emergency vehicle delay (s)", true, RunResult::emergencyDelay),
        new Metric("Average vehicles queuing", true, RunResult::averageQueue),
        new Metric("Longest total queue", true, RunResult::maxQueue),
        new Metric("Congested road-minutes", true, RunResult::congestedRoadMinutes),
        new Metric("Congestion alerts", true, RunResult::alerts),
        new Metric("Trips completed in the hour", false, RunResult::completed));

    private Comparison() {
    }

    static Map<ControlMode, List<RunResult>> compare(Scenario scenario, int runs) {
        ControlMode[] modes = ControlMode.values();
        List<RunResult> all = IntStream.range(0, modes.length * runs).parallel()
            .mapToObj(i -> runOnce(scenario, modes[i / runs].create(), 1 + i % runs)).toList();
        Map<ControlMode, List<RunResult>> results = new EnumMap<>(ControlMode.class);
        for (ControlMode mode : modes) {
            int start = mode.ordinal() * runs;
            results.put(mode, all.subList(start, start + runs));
        }
        return results;
    }

    static RunResult runOnce(Scenario scenario, SignalController controller, long seed) {
        List<Trip> trips = Simulation.generateTrips(scenario, seed, DURATION);
        Simulation simulation = new Simulation(scenario, trips, controller);
        simulation.runUntil(DURATION);
        return simulation.result();
    }

    /** Percentage change from the fixed timer, as text. */
    static String change(double fixed, double value) {
        if (fixed == 0) return "n/a";
        return String.format(Locale.ROOT, "%+.0f%%", 100 * (value - fixed) / fixed);
    }

    static void printReport(int runs, Path csv) throws IOException {
        List<String> rows = new ArrayList<>();
        rows.add("scenario,metric,fixed,adaptive,adaptive_with_emergency_priority");
        System.out.printf("Averages over %d simulated hours per cell. Same traffic for every system.%n", runs);
        System.out.println("Percentages are changes from the fixed timer.");
        for (Scenario scenario : Scenario.values()) {
            Map<ControlMode, List<RunResult>> results = compare(scenario, runs);
            System.out.printf("%n%s%n", scenario.label);
            System.out.printf("  %-32s %10s %18s %22s%n", "", "Fixed", "Adaptive", "Adaptive + priority");
            for (Metric metric : METRICS) {
                double fixed = metric.average(results.get(ControlMode.FIXED));
                double adaptive = metric.average(results.get(ControlMode.ADAPTIVE));
                double priority = metric.average(results.get(ControlMode.ADAPTIVE_PRIORITY));
                System.out.printf(Locale.ROOT, "  %-32s %10.1f %10.1f %7s %14.1f %7s%n", metric.label(),
                    fixed, adaptive, change(fixed, adaptive), priority, change(fixed, priority));
                rows.add(String.format(Locale.ROOT, "\"%s\",\"%s\",%.2f,%.2f,%.2f",
                    scenario.label, metric.label(), fixed, adaptive, priority));
            }
            List<RunResult> fixedRuns = results.get(ControlMode.FIXED);
            List<RunResult> priorityRuns = results.get(ControlMode.ADAPTIVE_PRIORITY);
            int wins = 0;
            for (int i = 0; i < runs; i++) {
                if (priorityRuns.get(i).delay() < fixedRuns.get(i).delay()) wins++;
            }
            System.out.printf("  Adaptive + priority had the lower vehicle delay in %d of %d runs.%n", wins, runs);
        }
        Files.write(csv, rows);
        System.out.printf("%nSaved to %s%n", csv.toAbsolutePath());
    }

    /**
     * Searches for the fixed plan with the lowest delay over all scenarios. It
     * uses different seeds from the comparison, so the plan is not fitted to it.
     * Every set of green times is tried once; the best few are then measured
     * over several seeds, with and without a green wave towards the Island.
     */
    static void tune() {
        List<FixedTimeController.Plan> plans = new ArrayList<>();
        for (double main : new double[] {30, 40, 55}) {
            for (double cross : new double[] {20, 30, 40}) {
                for (double left : new double[] {10, 15, 20, 27}) {
                    plans.add(new FixedTimeController.Plan(main, left, cross, left, 0));
                }
            }
        }
        List<FixedTimeController.Plan> shortlist = new ArrayList<>();
        for (Scored s : rank(plans, 1001, 1).subList(0, 5)) {
            FixedTimeController.Plan p = s.plan;
            shortlist.add(p);
            shortlist.add(new FixedTimeController.Plan(
                p.mainThrough(), p.mainLeft(), p.crossThrough(), p.crossLeft(), 19));
        }
        System.out.println("Best fixed plans (average delay per vehicle over all scenarios):");
        for (Scored s : rank(shortlist, 2001, 4)) {
            System.out.printf(Locale.ROOT, "  %6.1f s  %s%n", s.delay, s.plan);
        }
    }

    private record Scored(FixedTimeController.Plan plan, double delay) {
    }

    private static List<Scored> rank(List<FixedTimeController.Plan> plans, long firstSeed, int seeds) {
        Scenario[] scenarios = Scenario.values();
        int each = scenarios.length * seeds;
        double[] delays = IntStream.range(0, plans.size() * each).parallel().mapToDouble(i ->
            runOnce(scenarios[i % scenarios.length], new FixedTimeController(plans.get(i / each)),
                firstSeed + i % each / scenarios.length).delay()).toArray();
        List<Scored> scored = new ArrayList<>();
        for (int p = 0; p < plans.size(); p++) {
            double average = Arrays.stream(delays, p * each, (p + 1) * each).average().orElse(0);
            scored.add(new Scored(plans.get(p), average));
        }
        scored.sort(Comparator.comparingDouble(Scored::delay));
        return scored;
    }
}

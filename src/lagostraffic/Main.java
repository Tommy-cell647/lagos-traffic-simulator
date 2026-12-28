package lagostraffic;

import java.io.IOException;
import java.nio.file.Path;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) throws IOException {
        String command = args.length == 0 ? "window" : args[0];
        switch (command) {
            case "window" -> SimulatorWindow.open();
            case "compare" -> Comparison.printReport(Comparison.RUNS, Path.of("results.csv"));
            case "tune" -> Comparison.tune();
            default -> {
                System.err.println("Unknown command: " + command + ". Use: window, compare or tune");
                System.exit(1);
            }
        }
    }
}

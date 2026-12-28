package lagostraffic;

import java.awt.Color;

enum CongestionLevel {
    FREE("Free flow", 0, new Color(0x3A4656)),
    BUILDING("Building up", 0.25, new Color(0x8A7420)),
    GO_SLOW("Go-slow", 0.50, new Color(0xB5561C)),
    GRIDLOCK("Gridlock", 0.80, new Color(0xA3202F));

    private static final CongestionLevel[] LEVELS = values();

    final String label;
    final double threshold;
    final Color color;

    CongestionLevel(String label, double threshold, Color color) {
        this.label = label;
        this.threshold = threshold;
        this.color = color;
    }

    static CongestionLevel of(double queueShare) {
        CongestionLevel level = FREE;
        for (CongestionLevel candidate : LEVELS) {
            if (queueShare >= candidate.threshold) level = candidate;
        }
        return level;
    }
}

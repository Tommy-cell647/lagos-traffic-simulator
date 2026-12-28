package lagostraffic;

import java.util.EnumMap;
import java.util.Map;

/** A signal-controlled crossroads. Roads are keyed by the direction traffic travels on them. */
final class Junction {
    final String name;
    final int row;
    final int column;
    final Map<Direction, Road> incoming = new EnumMap<>(Direction.class);
    final Map<Direction, Road> outgoing = new EnumMap<>(Direction.class);
    final TrafficSignal signal = new TrafficSignal();

    Junction(String name, int row, int column) {
        this.name = name;
        this.row = row;
        this.column = column;
    }
}

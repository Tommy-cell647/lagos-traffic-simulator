package lagostraffic;

import java.util.ArrayList;
import java.util.List;

/**
 * Twelve junctions named after places along three Lagos corridors. The layout
 * is a simplified grid, not a surveyed map. The left edge is the Ikeja/Ikorodu
 * side and the right edge leads to Lagos Island.
 */
final class RoadNetwork {
    static final int ROWS = 3;
    static final int COLUMNS = 4;

    private static final String[][] NAMES = {
        {"Ogudu", "Gbagada", "Akoka", "Oyingbo"},
        {"Maryland", "Palmgrove", "Yaba", "Ebute Metta"},
        {"Oshodi", "Mushin", "Ojuelegba", "Costain"},
    };

    final Junction[][] grid = new Junction[ROWS][COLUMNS];
    final List<Junction> junctions = new ArrayList<>();
    final List<Road> roads = new ArrayList<>();
    final List<Road> entries = new ArrayList<>();
    final List<Road> exits = new ArrayList<>();

    RoadNetwork() {
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLUMNS; c++) {
                grid[r][c] = new Junction(NAMES[r][c], r, c);
                junctions.add(grid[r][c]);
            }
        }
        for (Junction junction : junctions) {
            for (Direction d : Direction.values()) {
                Junction neighbour = at(junction.row + d.dy, junction.column + d.dx);
                Road out = addRoad(junction, neighbour, d);
                if (neighbour == null) {
                    exits.add(out);
                    entries.add(addRoad(null, junction, d.opposite()));
                }
            }
        }
    }

    Junction at(int row, int column) {
        boolean inside = row >= 0 && row < ROWS && column >= 0 && column < COLUMNS;
        return inside ? grid[row][column] : null;
    }

    private Road addRoad(Junction from, Junction to, Direction heading) {
        String start = from == null ? edgeName(heading.opposite()) : from.name;
        String end = to == null ? edgeName(heading) : to.name;
        Road road = new Road(roads.size(), start + " to " + end, from, to, heading);
        roads.add(road);
        if (from != null) from.outgoing.put(heading, road);
        if (to != null) to.incoming.put(heading, road);
        return road;
    }

    static String edgeName(Direction side) {
        return switch (side) {
            case WEST -> "Ikeja side";
            case EAST -> "Lagos Island";
            case NORTH -> "Lagoon side";
            case SOUTH -> "Isolo/Surulere side";
        };
    }
}

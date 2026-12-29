package lagostraffic;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Twelve signalled junctions named after places in Lagos, joined by different
 * kinds of road. The layout is a sketch, not a surveyed map. The left edge is
 * the Ikeja/Ikorodu side and the right edge leads to Lagos Island.
 */
final class RoadNetwork {
    static final int ROWS = 3;
    static final int COLUMNS = 4;
    static final double WIDTH = 1500;
    static final double HEIGHT = 1200;

    /** Drawn width of a lane. Wider than life, so that vehicles can be seen. */
    static final double LANE_WIDTH = 7;
    /** Half the width of a junction on the map. */
    static final double BOX = 3 * LANE_WIDTH;
    /** How far a flyover swings out so the junctions beneath stay visible. */
    private static final double FLYOVER_SWING = 88;

    final Junction[][] grid = new Junction[ROWS][COLUMNS];
    /** Junctions with traffic lights. */
    final List<Junction> junctions = new ArrayList<>();
    /** Where flyover slip roads leave and join. */
    final List<Junction> slipRoads = new ArrayList<>();
    final List<Road> roads = new ArrayList<>();
    final List<Road> entries = new ArrayList<>();
    final List<Road> exits = new ArrayList<>();

    RoadNetwork() {
        Junction ogudu = junction("Ogudu", 270, 350, 0, 0);
        Junction gbagada = junction("Gbagada", 560, 320, 0, 1);
        Junction akoka = junction("Akoka", 850, 360, 0, 2);
        Junction oyingbo = junction("Oyingbo", 1210, 330, 0, 3);
        Junction maryland = junction("Maryland", 240, 640, 1, 0);
        Junction palmgrove = junction("Palmgrove", 610, 630, 1, 1);
        Junction yaba = junction("Yaba", 860, 645, 1, 2);
        Junction ebuteMetta = junction("Ebute Metta", 1240, 635, 1, 3);
        Junction oshodi = junction("Oshodi", 290, 930, 2, 0);
        Junction mushin = junction("Mushin", 550, 905, 2, 1);
        Junction ojuelegba = junction("Ojuelegba", 890, 930, 2, 2);
        Junction costain = junction("Costain", 1230, 920, 2, 3);
        Junction ikoroduWest = slipRoad("Ikorodu Road slip (Maryland)", 425, 635);
        Junction ikoroduEast = slipRoad("Ikorodu Road slip (Ebute Metta)", 1050, 640);
        Junction ojuelegbaWest = slipRoad("Ojuelegba slip (Mushin)", 720, 915);
        Junction ojuelegbaEast = slipRoad("Ojuelegba slip (Costain)", 1060, 925);

        chain(RoadType.EXPRESSWAY, Direction.EAST, ogudu, gbagada, akoka, oyingbo);
        chain(RoadType.MAIN_ROAD, Direction.EAST,
            maryland, ikoroduWest, palmgrove, yaba, ikoroduEast, ebuteMetta);
        chain(RoadType.MAIN_ROAD, Direction.EAST,
            oshodi, mushin, ojuelegbaWest, ojuelegba, ojuelegbaEast, costain);
        chain(RoadType.MAIN_ROAD, Direction.SOUTH, ogudu, maryland, oshodi);
        chain(RoadType.STREET, Direction.SOUTH, gbagada, palmgrove, mushin);
        chain(RoadType.STREET, Direction.SOUTH, akoka, yaba, ojuelegba);
        chain(RoadType.MAIN_ROAD, Direction.SOUTH, oyingbo, ebuteMetta, costain);

        flyover("Ikorodu Road flyover", ikoroduWest, ikoroduEast);
        flyover("Ojuelegba flyover", ojuelegbaWest, ojuelegbaEast);

        // A long way round over the water, but with no traffic lights on it.
        link("Lagoon bridge to Oyingbo", RoadType.BRIDGE, ogudu, oyingbo, Direction.NORTH, Direction.SOUTH, 330);
        link("Lagoon bridge to Ogudu", RoadType.BRIDGE, oyingbo, ogudu, Direction.NORTH, Direction.SOUTH, 330);

        gate(ogudu, Direction.WEST, RoadType.EXPRESSWAY, 20);
        gate(maryland, Direction.WEST, RoadType.MAIN_ROAD, 20);
        gate(oshodi, Direction.WEST, RoadType.MAIN_ROAD, 20);
        gate(oyingbo, Direction.EAST, RoadType.EXPRESSWAY, WIDTH - 20);
        gate(ebuteMetta, Direction.EAST, RoadType.MAIN_ROAD, WIDTH - 20);
        gate(costain, Direction.EAST, RoadType.MAIN_ROAD, WIDTH - 20);
        gate(gbagada, Direction.NORTH, RoadType.STREET, 150);
        gate(akoka, Direction.NORTH, RoadType.STREET, 150);
        gate(oshodi, Direction.SOUTH, RoadType.MAIN_ROAD, HEIGHT - 20);
        gate(mushin, Direction.SOUTH, RoadType.STREET, HEIGHT - 20);
        gate(ojuelegba, Direction.SOUTH, RoadType.STREET, HEIGHT - 20);
        gate(costain, Direction.SOUTH, RoadType.MAIN_ROAD, HEIGHT - 20);
    }

    private Junction junction(String name, double x, double y, int row, int column) {
        Junction junction = new Junction(name, x, y, row, column, true);
        grid[row][column] = junction;
        junctions.add(junction);
        return junction;
    }

    private Junction slipRoad(String name, double x, double y) {
        Junction junction = new Junction(name, x, y, -1, -1, false);
        slipRoads.add(junction);
        return junction;
    }

    /** Two-way roads joining each junction to the next. */
    private void chain(RoadType type, Direction direction, Junction... stops) {
        for (int i = 0; i + 1 < stops.length; i++) {
            Junction a = stops[i];
            Junction b = stops[i + 1];
            double bend = a.centre.distance(b.centre) * 0.35;
            link(a.name + " to " + b.name, type, a, b, direction, direction, bend);
            link(b.name + " to " + a.name, type, b, a, direction.opposite(), direction.opposite(), bend);
        }
    }

    private void link(String name, RoadType type, Junction a, Junction b,
                      Direction leaving, Direction arriving, double bend) {
        RoadPath path = RoadPath.curve(edge(a, leaving), leaving, edge(b, arriving.opposite()), arriving, bend);
        add(new Road(roads.size(), name, type, a, b, leaving, arriving, path));
    }

    /** A pair of one-way flyovers, one each side of the road beneath. */
    private void flyover(String name, Junction west, Junction east) {
        flyoverSide(name + " towards the Island", west, east, Direction.EAST);
        flyoverSide(name + " towards the Mainland", east, west, Direction.WEST);
    }

    private void flyoverSide(String name, Junction a, Junction b, Direction d) {
        double beside = BOX + LANE_WIDTH;
        Point2D start = edge(a, d);
        Point2D end = edge(b, d.opposite());
        Point2D from = new Point2D.Double(start.getX(), start.getY() + d.dx * beside);
        Point2D to = new Point2D.Double(end.getX(), end.getY() + d.dx * beside);
        double deck = (a.centre.getY() + b.centre.getY()) / 2 + d.dx * FLYOVER_SWING;
        // Rise early and come down late, so the deck is clear of the junctions.
        double ramp = (to.getX() - from.getX()) * 0.25;
        Point2D rise = new Point2D.Double(from.getX() + ramp, deck);
        Point2D fall = new Point2D.Double(to.getX() - ramp, deck);
        double bend = Math.abs(ramp) * 0.5;
        RoadPath path = RoadPath.curve(from, d, rise, d, bend);
        path.curveTo(d, fall, d, bend);
        path.curveTo(d, to, d, bend);
        add(new Road(roads.size(), name, RoadType.FLYOVER, a, b, d, d, path));
    }

    /** A road in and a road out at the edge of the map. */
    private void gate(Junction junction, Direction side, RoadType type, double edge) {
        Point2D inner = edge(junction, side);
        Point2D outer = side.isEastWest()
            ? new Point2D.Double(edge, inner.getY()) : new Point2D.Double(inner.getX(), edge);
        double bend = inner.distance(outer) / 3;
        Direction in = side.opposite();
        Road exit = new Road(roads.size(), junction.name + " to " + edgeName(side), type,
            junction, null, side, side, RoadPath.curve(inner, side, outer, side, bend));
        add(exit);
        exits.add(exit);
        Road entry = new Road(roads.size(), edgeName(side) + " to " + junction.name, type,
            null, junction, in, in, RoadPath.curve(outer, in, inner, in, bend));
        add(entry);
        entries.add(entry);
    }

    private void add(Road road) {
        roads.add(road);
        if (road.from != null) road.from.outgoing.add(road);
        if (road.to != null) road.to.incoming.add(road);
    }

    private static Point2D edge(Junction junction, Direction side) {
        return new Point2D.Double(junction.centre.getX() + side.dx * BOX,
            junction.centre.getY() + side.dy * BOX);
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

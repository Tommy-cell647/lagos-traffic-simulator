package lagostraffic;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import javax.swing.JPanel;

/**
 * Draws one simulation from above. Roads are drawn wider than life so that
 * vehicles stay visible; this affects only the picture, not the simulation.
 */
final class NetworkPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final double SPACING = Road.LENGTH + Road.JUNCTION_SIZE;
    private static final double BOX = Road.JUNCTION_SIZE * 2;
    private static final double LANE_WIDTH = BOX / (2 * Road.LANES);
    private static final double ROAD = SPACING - BOX;
    /** Drawn length of one simulated metre along a road. */
    private static final double METRE = ROAD / Road.LENGTH;
    private static final double MAP_WIDTH = SPACING * (RoadNetwork.COLUMNS + 1);
    private static final double MAP_HEIGHT = SPACING * (RoadNetwork.ROWS + 1);

    static final Color BACKGROUND = new Color(0x151B24);
    private static final Color JUNCTION = new Color(0x2C3643);
    private static final Color TEXT = new Color(0xE8EDF3);
    private static final Color MUTED = new Color(0x9AA7B6);
    private static final Color GREEN = new Color(0x35D07F);
    private static final Color YELLOW = new Color(0xFFD23F);
    private static final Color RED = new Color(0xF0454F);

    private transient Simulation simulation;

    NetworkPanel() {
        setBackground(BACKGROUND);
    }

    void show(Simulation simulation) {
        this.simulation = simulation;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (simulation == null) return;
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        double scale = Math.min(getWidth() / MAP_WIDTH, getHeight() / MAP_HEIGHT);
        g.translate((getWidth() - MAP_WIDTH * scale) / 2, (getHeight() - MAP_HEIGHT * scale) / 2);

        AffineTransform screen = g.getTransform();
        g.scale(scale, scale);
        for (Road road : simulation.network.roads) drawRoad(g, road);
        for (Junction junction : simulation.network.junctions) {
            Point2D c = centre(junction);
            g.setColor(JUNCTION);
            g.fill(square(c.getX(), c.getY(), BOX));
        }
        for (Vehicle v : simulation.activeVehicles()) drawVehicle(g, v);
        for (Junction junction : simulation.network.junctions) drawLights(g, junction);

        // Labels are drawn unscaled so they stay readable at any window size.
        g.setTransform(screen);
        drawLabels(g, scale);
        g.dispose();
    }

    private void drawRoad(Graphics2D g, Road road) {
        CongestionLevel level = road.isExit() ? CongestionLevel.FREE : simulation.congestion.level(road);
        g.setColor(level.color);
        Point2D start = point(road, 1, 0);
        Point2D end = point(road, 1, Road.LENGTH);
        double half = LANE_WIDTH * Road.LANES / 2 - 0.4;
        double x = Math.min(start.getX(), end.getX());
        double y = Math.min(start.getY(), end.getY());
        g.fill(road.heading.isEastWest()
            ? new Rectangle2D.Double(x, y - half, ROAD, 2 * half)
            : new Rectangle2D.Double(x - half, y, 2 * half, ROAD));
    }

    private void drawVehicle(Graphics2D g, Vehicle v) {
        Road road = v.road();
        Point2D front;
        Direction heading = road.heading;
        if (v.position < 0 && v.previousRoad != null) {
            // Crossing a junction: slide from the old stop line to the new road.
            double share = 1 + v.position / Road.JUNCTION_SIZE;
            Point2D a = point(v.previousRoad, v.previousLane, Road.LENGTH);
            Point2D b = point(road, v.lane, 0);
            front = new Point2D.Double(a.getX() + (b.getX() - a.getX()) * share,
                a.getY() + (b.getY() - a.getY()) * share);
            if (share < 0.5) heading = v.previousRoad.heading;
        } else {
            front = point(road, v.lane, v.position);
        }
        double length = v.type.length * METRE;
        double width = LANE_WIDTH * 0.6;
        AffineTransform saved = g.getTransform();
        g.translate(front.getX(), front.getY());
        g.rotate(Math.atan2(heading.dy, heading.dx));
        g.setColor(v.type.color);
        g.fill(new Rectangle2D.Double(-length, -width / 2, length, width));
        if (v.type == VehicleType.DANFO) {
            g.setColor(Color.BLACK);
            g.fill(new Rectangle2D.Double(-length, -width / 6, length, width / 3));
        }
        if (v.type.isEmergency()) {
            boolean flash = (long) (simulation.time() * 2) % 2 == 0;
            g.setColor(flash ? Color.WHITE : v.type.color);
            g.setStroke(new BasicStroke(2.5f));
            g.draw(new Ellipse2D.Double(-length / 2 - 16, -16, 32, 32));
        }
        g.setTransform(saved);
    }

    /** One lamp per lane, just past each stop line. */
    private void drawLights(Graphics2D g, Junction junction) {
        TrafficSignal signal = junction.signal;
        for (Road road : junction.incoming.values()) {
            for (int lane = 0; lane < Road.LANES; lane++) {
                Phase phase = Phase.of(road.heading, lane == 2 ? Movement.LEFT : Movement.STRAIGHT);
                Color color = RED;
                if (phase == signal.phase() && signal.state() == TrafficSignal.State.GREEN) color = GREEN;
                if (phase == signal.phase() && signal.state() == TrafficSignal.State.YELLOW) color = YELLOW;
                Point2D p = point(road, lane, Road.LENGTH + 5);
                g.setColor(color);
                g.fill(square(p.getX(), p.getY(), 7.5));
            }
        }
    }

    private void drawLabels(Graphics2D g, double scale) {
        float size = (float) Math.max(11, Math.min(15, 17 * scale));
        g.setFont(getFont().deriveFont(Font.BOLD, size));
        FontMetrics metrics = g.getFontMetrics();
        double gap = (BOX / 2 + 4) * scale;
        g.setColor(TEXT);
        for (Junction junction : simulation.network.junctions) {
            Point2D c = centre(junction);
            g.drawString(junction.name, (float) (c.getX() * scale + gap),
                (float) (c.getY() * scale - gap));
        }
        g.setColor(MUTED);
        double middleY = SPACING * 2 * scale;
        g.drawString("From " + RoadNetwork.edgeName(Direction.WEST), 4f, (float) (middleY + gap + size));
        String island = RoadNetwork.edgeName(Direction.EAST);
        g.drawString(island, (float) (MAP_WIDTH * scale - metrics.stringWidth(island) - 4),
            (float) (middleY + gap + size));
    }

    private static Point2D centre(Junction junction) {
        return new Point2D.Double((junction.column + 1) * SPACING, (junction.row + 1) * SPACING);
    }

    /** Centre of a lane at a distance along a road. Traffic keeps right, as in Nigeria. */
    private static Point2D point(Road road, int lane, double position) {
        Direction d = road.heading;
        double along = BOX / 2 + position * METRE;
        Point2D origin;
        if (road.from != null) {
            origin = centre(road.from);
        } else {
            origin = centre(road.to);
            along -= SPACING;
        }
        double side = (Road.LANES - lane - 0.5) * LANE_WIDTH;
        Direction right = d.right();
        return new Point2D.Double(origin.getX() + d.dx * along + right.dx * side,
            origin.getY() + d.dy * along + right.dy * side);
    }

    private static Rectangle2D square(double x, double y, double size) {
        return new Rectangle2D.Double(x - size / 2, y - size / 2, size, size);
    }

}

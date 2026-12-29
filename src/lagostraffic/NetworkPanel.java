package lagostraffic;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.JPanel;

/**
 * Draws one simulation from above. Roads and vehicles are drawn wider than life
 * so they stay visible; this affects only the picture, not the simulation.
 */
final class NetworkPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final double LANE = RoadNetwork.LANE_WIDTH;
    private static final double BOX = RoadNetwork.BOX;
    private static final int MINIMAP_WIDTH = 190;
    private static final int MINIMAP_MARGIN = 10;
    private static final int MINIMAP_REFRESH_MILLISECONDS = 500;
    /** Below this many pixels per metre, vehicles are too small for detail. */
    private static final double DETAIL_SCALE = 1.0;

    static final Color BACKGROUND = new Color(0x1B2622);
    private static final Color WATER = new Color(0x163A52);
    private static final Color SHORE = new Color(0x5E5A45);
    private static final Color ASPHALT = new Color(0x3B424C);
    private static final Color EXPRESSWAY = new Color(0x2B3038);
    private static final Color STREET = new Color(0x55504A);
    private static final Color CONCRETE = new Color(0x7C8590);
    private static final Color PARAPET = new Color(0xD3D9DF);
    private static final Color MARKING = new Color(0xDDE2E7);
    private static final Color CENTRE_LINE = new Color(0xE3B341);
    private static final Color TEXT = new Color(0xF1F4F7);
    private static final Color GREEN = new Color(0x2FE07F);
    private static final Color YELLOW = new Color(0xFFD23F);
    private static final Color RED = new Color(0xFF3B47);

    private final transient MapView view;
    private transient Simulation simulation;
    private transient Point2D dragFrom;
    /** The roads never change, so they are drawn once for each view and reused. */
    private transient BufferedImage background;
    private String backgroundKey = "";
    private transient BufferedImage minimapImage;
    private long minimapDrawnAt;

    NetworkPanel(MapView view) {
        this.view = view;
        setBackground(BACKGROUND);
        setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        view.onChange(this::repaint);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                zoom(Math.pow(1.2, -e.getPreciseWheelRotation()), e.getX(), e.getY());
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (minimap().contains(e.getPoint())) {
                    lookAtMinimap(e);
                    dragFrom = null;
                } else {
                    dragFrom = toMap(e.getX(), e.getY());
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragFrom == null) {
                    lookAtMinimap(e);
                    return;
                }
                Point2D now = toMap(e.getX(), e.getY());
                view.show(view.centreX() + dragFrom.getX() - now.getX(),
                    view.centreY() + dragFrom.getY() - now.getY(), scale());
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
    }

    void show(Simulation simulation) {
        this.simulation = simulation;
        repaint();
    }

    /** Zooms so that the point under the cursor stays where it is. */
    void zoom(double factor, double x, double y) {
        Point2D fixed = toMap(x, y);
        view.show(view.centreX(), view.centreY(), scale() * factor);
        Point2D moved = toMap(x, y);
        view.show(view.centreX() + fixed.getX() - moved.getX(),
            view.centreY() + fixed.getY() - moved.getY(), scale());
    }

    private double scale() {
        return view.scaleFor(Math.max(1, getWidth()), Math.max(1, getHeight()));
    }

    private Point2D toMap(double x, double y) {
        return new Point2D.Double(view.centreX() + (x - getWidth() / 2.0) / scale(),
            view.centreY() + (y - getHeight() / 2.0) / scale());
    }

    private Rectangle2D minimap() {
        double height = MINIMAP_WIDTH * RoadNetwork.HEIGHT / RoadNetwork.WIDTH;
        return new Rectangle2D.Double(getWidth() - MINIMAP_WIDTH - MINIMAP_MARGIN,
            getHeight() - height - MINIMAP_MARGIN, MINIMAP_WIDTH, height);
    }

    private void lookAtMinimap(MouseEvent e) {
        Rectangle2D area = minimap();
        double metres = RoadNetwork.WIDTH / area.getWidth();
        view.show((e.getX() - area.getX()) * metres, (e.getY() - area.getY()) * metres,
            Math.max(scale(), MapView.CLOSE_UP));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (simulation == null) return;
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        AffineTransform screen = g.getTransform();
        double scale = scale();
        drawBackground(g, screen.getScaleX());
        lookAtMap(g, scale);
        List<Road> roads = simulation.network.roads;
        for (Road road : roads) {
            double width = road.type.lanes * LANE;
            if (road.type != RoadType.FLYOVER) drawCongestion(g, road, width / 2, width);
        }
        for (Junction junction : simulation.network.junctions) drawStopLines(g, junction);
        for (Road road : roads) if (road.type != RoadType.FLYOVER) drawVehicles(g, road, scale);
        for (Road road : roads) if (road.type == RoadType.FLYOVER) drawFlyover(g, road);
        for (Road road : roads) if (road.type == RoadType.FLYOVER) drawVehicles(g, road, scale);
        for (Junction junction : simulation.network.junctions) drawTrafficLights(g, junction, scale);

        AffineTransform map = g.getTransform();
        g.setTransform(screen);
        drawLabels(g, scale);
        if (scale * RoadNetwork.WIDTH > getWidth() * 1.05) drawMinimap(g);
        g.setTransform(map);
        g.dispose();
    }

    private void lookAtMap(Graphics2D g, double scale) {
        g.translate(getWidth() / 2.0, getHeight() / 2.0);
        g.scale(scale, scale);
        g.translate(-view.centreX(), -view.centreY());
    }

    private void drawBackground(Graphics2D g, double pixelScale) {
        int width = (int) Math.ceil(getWidth() * pixelScale);
        int height = (int) Math.ceil(getHeight() * pixelScale);
        String key = width + " " + height + " " + scale() + " " + view.centreX() + " " + view.centreY();
        if (!key.equals(backgroundKey)) {
            if (background == null || background.getWidth() != width || background.getHeight() != height) {
                background = getGraphicsConfiguration().createCompatibleImage(width, height);
            }
            Graphics2D b = background.createGraphics();
            b.setRenderingHints(g.getRenderingHints());
            b.setColor(BACKGROUND);
            b.fillRect(0, 0, width, height);
            b.scale(pixelScale, pixelScale);
            b.clipRect(0, 0, getWidth(), getHeight());
            lookAtMap(b, scale());
            drawLagoon(b);
            RoadNetwork network = simulation.network;
            for (Road road : network.roads) if (road.type != RoadType.FLYOVER) drawSurface(b, road);
            for (Junction slip : network.slipRoads) drawSlipRoad(b, slip);
            for (Road road : network.roads) if (road.type == RoadType.FLYOVER) drawRamps(b, road);
            for (Junction junction : network.junctions) drawJunction(b, junction);
            b.dispose();
            backgroundKey = key;
        }
        g.drawImage(background, 0, 0, getWidth(), getHeight(), null);
    }

    // Roads

    private static void drawLagoon(Graphics2D g) {
        Path2D water = new Path2D.Double();
        water.moveTo(-4000, -4000);
        water.lineTo(-4000, 60);
        water.lineTo(150, 60);
        water.curveTo(300, 60, 330, 215, 430, 190);
        water.curveTo(600, 120, 700, 175, 850, 150);
        water.curveTo(980, 130, 1090, 235, 1170, 180);
        water.curveTo(1230, 100, 1300, 60, 1400, 60);
        water.lineTo(5000, 60);
        water.lineTo(5000, -4000);
        water.closePath();
        g.setColor(WATER);
        g.fill(water);
        g.setColor(SHORE);
        g.setStroke(new BasicStroke(5));
        g.draw(water);
    }

    private static Color surface(RoadType type) {
        return switch (type) {
            case EXPRESSWAY -> EXPRESSWAY;
            case MAIN_ROAD -> ASPHALT;
            case STREET -> STREET;
            case FLYOVER, BRIDGE -> CONCRETE;
        };
    }

    private static void drawSurface(Graphics2D g, Road road) {
        double width = road.type.lanes * LANE;
        drawBand(g, road, width / 2, width, surface(road.type));
        switch (road.type) {
            case EXPRESSWAY -> {
                drawLanes(g, road, 0, 10, 8);
                drawLine(g, road, width - 0.8, 0.8, MARKING);
                // Concrete barrier between the two directions.
                drawLine(g, road, 0, 2.4, PARAPET);
            }
            case MAIN_ROAD -> {
                drawLanes(g, road, 0, 5, 6);
                drawLine(g, road, 0.8, 0.7, CENTRE_LINE);
            }
            case STREET -> {
                // Local streets have only a broken centre line, and a pavement.
                g.setColor(MARKING);
                g.setStroke(dashes(0.6, 4, 7));
                g.draw(road.path.line(0));
                drawLine(g, road, width, 1.2, new Color(0x857C70));
            }
            case BRIDGE -> {
                drawLanes(g, road, 0, 10, 8);
                drawLine(g, road, 0, 2.4, PARAPET);
                drawLine(g, road, width, 2.2, PARAPET);
            }
            case FLYOVER -> throw new IllegalArgumentException("Flyovers are drawn above the surface");
        }
    }

    private static boolean onScreen(Graphics2D g, Road road) {
        Rectangle2D area = road.path.bounds();
        return g.getClipBounds() == null || g.getClipBounds().intersects(area.getX() - 2 * BOX,
            area.getY() - 2 * BOX, area.getWidth() + 4 * BOX, area.getHeight() + 4 * BOX);
    }

    private void drawFlyover(Graphics2D g, Road road) {
        if (!onScreen(g, road)) return;
        double width = road.type.lanes * LANE;
        Composite solid = g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
        AffineTransform saved = g.getTransform();
        g.translate(4, 9);
        drawBand(g, road, 0, width + 4, Color.BLACK);
        g.setTransform(saved);
        g.setComposite(solid);
        drawBand(g, road, 0, width + 3, PARAPET);
        drawBand(g, road, 0, width, CONCRETE);
        drawCongestion(g, road, 0, width);
        drawLanes(g, road, -width / 2, 10, 8);
        // Expansion joints, so the deck reads as a raised structure.
        g.setColor(new Color(0x59616B));
        g.setStroke(new BasicStroke(0.6f));
        for (double at = 25; at < road.length; at += 25) {
            Path2D joint = new Path2D.Double();
            Point2D a = road.path.pointAt(at, -width / 2);
            Point2D b = road.path.pointAt(at, width / 2);
            joint.moveTo(a.getX(), a.getY());
            joint.lineTo(b.getX(), b.getY());
            g.draw(joint);
        }
    }

    /** The slip roads that join a flyover to the road below. */
    private static void drawRamps(Graphics2D g, Road road) {
        g.setColor(CONCRETE);
        g.setStroke(new BasicStroke((float) (road.type.lanes * LANE), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.draw(slip(road.from.arriving(road.heading), road, true));
        g.draw(slip(road, road.to.leaving(road.endHeading), false));
    }

    private static Path2D slip(Road a, Road b, boolean up) {
        Point2D p = up ? a.path.pointAt(a.length, 2 * LANE) : a.path.pointAt(a.length, 0);
        Point2D q = up ? b.path.pointAt(0, 0) : b.path.pointAt(0, 2 * LANE);
        double middle = (p.getX() + q.getX()) / 2;
        Path2D path = new Path2D.Double();
        path.moveTo(p.getX(), p.getY());
        path.curveTo(middle, p.getY(), middle, q.getY(), q.getX(), q.getY());
        return path;
    }

    private void drawCongestion(Graphics2D g, Road road, double centre, double width) {
        if (road.isExit() || !onScreen(g, road)) return;
        CongestionLevel level = simulation.congestion.level(road);
        if (level == CongestionLevel.FREE) return;
        Composite solid = g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.5f));
        drawBand(g, road, centre, width, level.color);
        g.setComposite(solid);
    }

    private static void drawBand(Graphics2D g, Road road, double centre, double width, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.draw(road.path.line(centre));
    }

    private static void drawLine(Graphics2D g, Road road, double at, double width, Color color) {
        drawBand(g, road, at, width, color);
    }

    private static void drawLanes(Graphics2D g, Road road, double leftEdge, double on, double off) {
        g.setColor(MARKING);
        g.setStroke(dashes(0.6, on, off));
        for (int lane = 1; lane < road.type.lanes; lane++) g.draw(road.path.line(leftEdge + lane * LANE));
    }

    private static BasicStroke dashes(double width, double on, double off) {
        return new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1,
            new float[] {(float) on, (float) off}, 0);
    }

    private static void drawSlipRoad(Graphics2D g, Junction slip) {
        Point2D c = slip.centre;
        g.setColor(ASPHALT);
        g.fill(new Rectangle2D.Double(c.getX() - BOX - 0.5, c.getY() - BOX, 2 * BOX + 1, 2 * BOX));
        g.setColor(CENTRE_LINE);
        g.fill(new Rectangle2D.Double(c.getX() - BOX, c.getY() - 1.15, 2 * BOX, 0.7));
        g.fill(new Rectangle2D.Double(c.getX() - BOX, c.getY() + 0.45, 2 * BOX, 0.7));
    }

    private static void drawJunction(Graphics2D g, Junction junction) {
        Point2D c = junction.centre;
        g.setColor(ASPHALT);
        g.fill(new RoundRectangle2D.Double(c.getX() - BOX - 1, c.getY() - BOX - 1,
            2 * BOX + 2, 2 * BOX + 2, 5, 5));
        // Zebra crossings just before each stop line.
        g.setColor(MARKING);
        for (Road road : junction.incoming) {
            double width = road.type.lanes * LANE;
            for (double right = 1.5; right < width; right += 3.5) {
                Path2D stripe = new Path2D.Double();
                Point2D a = road.path.pointAt(road.length, right);
                Direction d = road.endHeading;
                stripe.moveTo(a.getX() + d.dx * 1.5, a.getY() + d.dy * 1.5);
                stripe.lineTo(a.getX() + d.dx * 6, a.getY() + d.dy * 6);
                g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
                g.draw(stripe);
            }
        }
    }

    // Traffic lights

    private static Color lamp(TrafficSignal signal, Phase phase) {
        if (phase != signal.phase() || signal.state() == TrafficSignal.State.ALL_RED) return RED;
        return signal.state() == TrafficSignal.State.GREEN ? GREEN : YELLOW;
    }

    /** The stop line of each lane shows the colour that lane is facing. */
    private static void drawStopLines(Graphics2D g, Junction junction) {
        for (Road road : junction.incoming) {
            int last = road.type.lanes - 1;
            for (int lane = 0; lane <= last; lane++) {
                Phase phase = Phase.of(road.endHeading, lane == last ? Movement.LEFT : Movement.STRAIGHT);
                Point2D p = road.path.pointAt(road.length, laneOffset(road, lane));
                boolean across = road.endHeading.isEastWest();
                double w = across ? 1.8 : LANE - 1;
                double h = across ? LANE - 1 : 1.8;
                g.setColor(lamp(junction.signal, phase));
                g.fill(new Rectangle2D.Double(p.getX() - w / 2, p.getY() - h / 2, w, h));
            }
        }
    }

    /** Each approach has two signals on the kerb: one for ahead and right, one for left. */
    private static void drawTrafficLights(Graphics2D g, Junction junction, double scale) {
        for (Road road : junction.incoming) {
            // Signals keep a readable size when the whole map is shown.
            double size = Math.max(1, 0.9 / scale);
            Direction d = road.endHeading;
            Direction kerb = d.right();
            double x = junction.centre.getX() + (kerb.dx - d.dx) * (BOX + 9 * size);
            double y = junction.centre.getY() + (kerb.dy - d.dy) * (BOX + 11 * size);
            boolean detailed = scale >= DETAIL_SCALE;
            if (detailed) {
                drawSignal(g, x - 4.6, y, size, lamp(junction.signal, Phase.of(d, Movement.LEFT)), d.left());
                drawSignal(g, x + 4.6, y, size, lamp(junction.signal, Phase.of(d, Movement.STRAIGHT)), d);
            } else {
                drawSignal(g, x, y, size, lamp(junction.signal, Phase.of(d, Movement.STRAIGHT)), d);
            }
        }
    }

    /** A signal head with red, yellow and green lamps and an arrow for the way it controls. */
    private static void drawSignal(Graphics2D g, double x, double y, double size, Color lit, Direction way) {
        AffineTransform saved = g.getTransform();
        g.translate(x, y);
        g.scale(size, size);
        g.setColor(new Color(0x8D98A5));
        g.fill(new RoundRectangle2D.Double(-4.3, -9.3, 8.6, 18.6, 3.4, 3.4));
        g.setColor(new Color(0x0B0E12));
        g.fill(new RoundRectangle2D.Double(-3.6, -8.6, 7.2, 17.2, 2.6, 2.6));
        Color[] lamps = {RED, YELLOW, GREEN};
        for (int i = 0; i < lamps.length; i++) {
            double cy = (i - 1) * 5.5;
            boolean on = lamps[i].equals(lit);
            if (on) {
                g.setColor(new Color(lit.getRed(), lit.getGreen(), lit.getBlue(), 90));
                g.fill(new Ellipse2D.Double(-4.6, cy - 4.6, 9.2, 9.2));
            }
            g.setColor(on ? lit : new Color(0x2A3038));
            g.fill(new Ellipse2D.Double(-2.5, cy - 2.5, 5, 5));
            if (on) {
                g.setColor(new Color(0x0B0E12));
                g.translate(0, cy);
                g.rotate(Math.atan2(way.dy, way.dx));
                Path2D arrow = new Path2D.Double();
                arrow.moveTo(1.8, 0);
                arrow.lineTo(-0.1, -1.5);
                arrow.lineTo(-0.1, -0.5);
                arrow.lineTo(-1.7, -0.5);
                arrow.lineTo(-1.7, 0.5);
                arrow.lineTo(-0.1, 0.5);
                arrow.lineTo(-0.1, 1.5);
                arrow.closePath();
                g.fill(arrow);
                g.rotate(-Math.atan2(way.dy, way.dx));
                g.translate(0, -cy);
            }
        }
        g.setTransform(saved);
    }

    // Vehicles

    /** How far to the driver's right of the road's centre line a lane lies. */
    private static double laneOffset(Road road, int lane) {
        double offset = (road.type.lanes - lane - 0.5) * LANE;
        return road.type == RoadType.FLYOVER ? offset - road.type.lanes * LANE / 2 : offset;
    }

    private void drawVehicles(Graphics2D g, Road road, double scale) {
        if (!onScreen(g, road)) return;
        Rectangle2D visible = g.getClipBounds();
        boolean flash = (long) (simulation.time() * 2) % 2 == 0;
        for (List<Vehicle> lane : road.lanes) {
            for (Vehicle v : lane) {
                Point2D front;
                double angle;
                if (v.position < 0 && v.previousRoad != null) {
                    double t = 1 + v.position / Road.JUNCTION_SIZE;
                    Road old = v.previousRoad;
                    Point2D a = old.path.pointAt(old.length, laneOffset(old, v.previousLane));
                    Point2D b = road.path.pointAt(0, laneOffset(road, v.lane));
                    front = crossing(a, b, old.endHeading, road.heading, t);
                    double before = old.path.angleAt(old.length);
                    double turn = Math.IEEEremainder(road.path.angleAt(0) - before, 2 * Math.PI);
                    angle = before + turn * t;
                } else {
                    double at = Math.max(0, v.position);
                    front = road.path.pointAt(at, laneOffset(road, v.lane));
                    // Use the middle of the vehicle, so long ones sit well on curves.
                    angle = road.path.angleAt(Math.max(0, at - v.type.length / 2));
                }
                if (visible != null && !visible.intersects(front.getX() - 40, front.getY() - 40, 80, 80)) continue;
                AffineTransform saved = g.getTransform();
                g.translate(front.getX(), front.getY());
                g.rotate(angle);
                if (scale >= DETAIL_SCALE) {
                    VehicleIcon.draw(g, v.type, v.paint, flash);
                } else {
                    double length = VehicleIcon.length(v.type);
                    g.setColor(v.type.color);
                    g.fill(new RoundRectangle2D.Double(-length, -2.4, length, 4.8, 2, 2));
                }
                if (v.type.isEmergency()) {
                    double radius = Math.max(9, 9 / scale);
                    g.setColor(flash ? Color.WHITE : v.type.color);
                    g.setStroke(new BasicStroke((float) Math.max(0.8, 1.5 / scale)));
                    g.draw(new Ellipse2D.Double(-v.type.length / 2 - radius, -radius, 2 * radius, 2 * radius));
                }
                g.setTransform(saved);
            }
        }
    }

    /** A point on the way across a junction: a smooth corner, or a straight line. */
    private static Point2D crossing(Point2D a, Point2D b, Direction in, Direction out, double t) {
        double u = 1 - t;
        if (in == out) {
            return new Point2D.Double(u * a.getX() + t * b.getX(), u * a.getY() + t * b.getY());
        }
        double cx = in.isEastWest() ? b.getX() : a.getX();
        double cy = in.isEastWest() ? a.getY() : b.getY();
        return new Point2D.Double(u * u * a.getX() + 2 * u * t * cx + t * t * b.getX(),
            u * u * a.getY() + 2 * u * t * cy + t * t * b.getY());
    }

    // Labels and minimap

    private Point2D toScreen(double x, double y, double scale) {
        return new Point2D.Double((x - view.centreX()) * scale + getWidth() / 2.0,
            (y - view.centreY()) * scale + getHeight() / 2.0);
    }

    private void drawLabels(Graphics2D g, double scale) {
        g.setFont(getFont().deriveFont(Font.BOLD, 13f));
        double size = Math.max(1, 0.9 / scale);
        for (Junction junction : simulation.network.junctions) {
            Point2D p = toScreen(junction.centre.getX() + BOX + 20 * size,
                junction.centre.getY() - BOX - 6 * size, scale);
            drawLabel(g, junction.name, p.getX(), p.getY());
        }
        if (scale >= 0.6) {
            g.setFont(getFont().deriveFont(Font.PLAIN, 12f));
            for (Road road : simulation.network.roads) {
                if (road.type == RoadType.FLYOVER) {
                    Point2D m = road.path.pointAt(road.length / 2, 0);
                    Point2D p = toScreen(m.getX(), m.getY() + road.heading.dx * 20, scale);
                    drawLabel(g, road.name.substring(0, road.name.indexOf(" towards")), p.getX() - 50, p.getY());
                }
            }
            Point2D bridge = toScreen(RoadNetwork.WIDTH / 2 - 60, 60, scale);
            drawLabel(g, RoadType.BRIDGE.label, bridge.getX(), bridge.getY());
        }
        Point2D west = toScreen(24, 700, scale);
        drawLabel(g, "From Ikeja", west.getX(), west.getY());
        Point2D east = toScreen(RoadNetwork.WIDTH - 10, 700, scale);
        String island = "To Lagos Island";
        drawLabel(g, island, east.getX() - g.getFontMetrics().stringWidth(island), east.getY());
    }

    private static void drawLabel(Graphics2D g, String text, double x, double y) {
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(new Color(0xC80E1418, true));
        g.fill(new RoundRectangle2D.Double(x - 5, y - metrics.getAscent() / 2.0 - 3,
            metrics.stringWidth(text) + 10, metrics.getAscent() + 7, 8, 8));
        g.setColor(TEXT);
        g.drawString(text, (float) x, (float) (y + metrics.getAscent() / 2.0));
    }

    /** The whole city in the corner, coloured by congestion, with a frame round the current view. */
    private void drawMinimap(Graphics2D g) {
        Rectangle2D area = minimap();
        double k = area.getWidth() / RoadNetwork.WIDTH;
        if (System.currentTimeMillis() - minimapDrawnAt > MINIMAP_REFRESH_MILLISECONDS) refreshMinimap(k);
        g.drawImage(minimapImage, (int) area.getX(), (int) area.getY(),
            (int) area.getWidth(), (int) area.getHeight(), null);
        AffineTransform saved = g.getTransform();
        g.clip(area);
        g.translate(area.getX(), area.getY());
        g.scale(k, k);
        g.setColor(TEXT);
        g.setStroke(new BasicStroke(10));
        double w = getWidth() / scale();
        double h = getHeight() / scale();
        g.draw(new Rectangle2D.Double(view.centreX() - w / 2, view.centreY() - h / 2, w, h));
        g.setTransform(saved);
    }

    /** Drawn at double size, so it stays sharp on high-resolution screens. */
    private void refreshMinimap(double k) {
        minimapDrawnAt = System.currentTimeMillis();
        if (minimapImage == null) {
            minimapImage = new BufferedImage(2 * MINIMAP_WIDTH,
                (int) (2 * k * RoadNetwork.HEIGHT), BufferedImage.TYPE_INT_RGB);
        }
        Graphics2D g = minimapImage.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x0E1418));
        g.fillRect(0, 0, minimapImage.getWidth(), minimapImage.getHeight());
        g.scale(2 * k, 2 * k);
        for (Road road : simulation.network.roads) {
            CongestionLevel level = road.isExit() ? CongestionLevel.FREE : simulation.congestion.level(road);
            drawBand(g, road, road.type == RoadType.FLYOVER ? 0 : 9, 16,
                level == CongestionLevel.FREE ? new Color(0x5C6875) : level.color.brighter());
        }
        g.dispose();
    }
}

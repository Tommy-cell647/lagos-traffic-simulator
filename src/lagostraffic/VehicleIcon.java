package lagostraffic;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.Icon;

/** Draws each kind of vehicle as seen from above. Sizes are in metres. */
final class VehicleIcon {
    private static final Color GLASS = new Color(0x22303F);
    private static final Color TYRE = new Color(0x0D1117);
    private static final Color HEADLIGHT = new Color(0xFFF3C4);
    private static final Color TAIL_LIGHT = new Color(0xD7263D);
    private static final Color[] PAINT = {
        new Color(0xE9EDF2), new Color(0xB9C2CC), new Color(0xC8372D), new Color(0x3D6FB6),
        new Color(0x5C6670), new Color(0x2F8F6B), new Color(0xA88B5E),
    };

    private VehicleIcon() {
    }

    /** Drawn length: a little longer than life, using part of the gap to the next vehicle. */
    static double length(VehicleType type) {
        return type.length + 1;
    }

    private static double width(VehicleType type) {
        return switch (type) {
            case KEKE -> 2.7;
            case CAR -> 3.5;
            case DANFO, AMBULANCE -> 3.9;
            case BRT_BUS, TRUCK, FIRE_ENGINE -> 4.3;
        };
    }

    /** Draws a vehicle facing right with the middle of its front bumper at the origin. */
    static void draw(Graphics2D g, VehicleType type, int paint, boolean flash) {
        double l = length(type);
        double w = width(type);
        switch (type) {
            case CAR -> car(g, l, w, PAINT[paint % PAINT.length]);
            case DANFO -> danfo(g, l, w);
            case KEKE -> keke(g, l, w);
            case BRT_BUS -> bus(g, l, w);
            case TRUCK -> truck(g, l, w);
            case AMBULANCE -> ambulance(g, l, w, flash);
            case FIRE_ENGINE -> fireEngine(g, l, w, flash);
        }
    }

    private static void car(Graphics2D g, double l, double w, Color color) {
        wheels(g, l, w, 0.2, 0.75);
        box(g, color, -l, l, w, 1.6);
        // Windscreen, cabin roof and rear window.
        box(g, GLASS, -l * 0.86, l * 0.58, w * 0.82, 1);
        box(g, color.brighter(), -l * 0.7, l * 0.26, w * 0.74, 0.6);
        lights(g, l, w);
    }

    private static void danfo(Graphics2D g, double l, double w) {
        Color yellow = VehicleType.DANFO.color;
        wheels(g, l, w, 0.2, 0.78);
        box(g, yellow, -l, l, w, 1);
        // The two black stripes every Lagos danfo carries.
        box(g, Color.BLACK, -l, l, w * 0.13, 0, -w * 0.33);
        box(g, Color.BLACK, -l, l, w * 0.13, 0, w * 0.33);
        box(g, GLASS, -l * 0.2, l * 0.13, w * 0.8, 0.4);
        box(g, GLASS, -l * 0.97, l * 0.07, w * 0.7, 0.3);
        // Roof rack.
        g.setColor(new Color(0x8A6A00));
        g.setStroke(new BasicStroke(0.25f));
        for (int i = 0; i < 4; i++) {
            double x = -l * (0.35 + 0.14 * i);
            g.draw(new Line2D.Double(x, -w * 0.2, x, w * 0.2));
        }
        lights(g, l, w);
    }

    private static void keke(Graphics2D g, double l, double w) {
        wheels(g, l, w, 0.72, 0.72);
        Path2D body = new Path2D.Double();
        body.moveTo(0, -w * 0.12);
        body.lineTo(-l * 0.4, -w * 0.5);
        body.lineTo(-l, -w * 0.5);
        body.lineTo(-l, w * 0.5);
        body.lineTo(-l * 0.4, w * 0.5);
        body.lineTo(0, w * 0.12);
        body.closePath();
        g.setColor(VehicleType.KEKE.color);
        g.fill(body);
        box(g, GLASS, -l * 0.42, l * 0.16, w * 0.66, 0.3);
        box(g, new Color(0xF3D34A), -l * 0.92, l * 0.42, w * 0.7, 0.5);
    }

    private static void bus(Graphics2D g, double l, double w) {
        Color blue = VehicleType.BRT_BUS.color;
        wheels(g, l, w, 0.14, 0.8);
        box(g, blue, -l, l, w, 0.9);
        box(g, Color.WHITE, -l * 0.95, l * 0.84, w * 0.5, 0.4);
        box(g, GLASS, -l * 0.07, l * 0.055, w * 0.84, 0.3);
        // Air-conditioning units and roof hatches.
        box(g, blue.darker(), -l * 0.34, l * 0.14, w * 0.34, 0.3);
        box(g, blue.darker(), -l * 0.82, l * 0.14, w * 0.34, 0.3);
        // Side windows.
        for (int i = 0; i < 6; i++) {
            double x = -l * (0.24 + 0.125 * i);
            box(g, GLASS, x, l * 0.09, w * 0.11, 0, -w * 0.41);
            box(g, GLASS, x, l * 0.09, w * 0.11, 0, w * 0.41);
        }
        lights(g, l, w);
    }

    private static void truck(Graphics2D g, double l, double w) {
        wheels(g, l, w, 0.1, 0.86);
        box(g, VehicleType.TRUCK.color, -l, l * 0.73, w, 0.3);
        g.setColor(VehicleType.TRUCK.color.darker());
        g.setStroke(new BasicStroke(0.3f));
        for (int i = 1; i < 6; i++) {
            double x = -l + l * 0.73 * i / 6;
            g.draw(new Line2D.Double(x, -w * 0.45, x, w * 0.45));
        }
        box(g, new Color(0xD9722E), -l * 0.24, l * 0.24, w * 0.92, 0.9);
        box(g, GLASS, -l * 0.09, l * 0.05, w * 0.76, 0.3);
        lights(g, l, w * 0.92);
    }

    private static void ambulance(Graphics2D g, double l, double w, boolean flash) {
        wheels(g, l, w, 0.2, 0.78);
        box(g, Color.WHITE, -l, l, w, 1);
        box(g, GLASS, -l * 0.27, l * 0.13, w * 0.8, 0.4);
        Color red = new Color(0xE0182D);
        box(g, red, -l * 0.8, l * 0.36, w * 0.2, 0);
        box(g, red, -l * 0.67, l * 0.1, w * 0.7, 0);
        beacons(g, -l * 0.36, w, flash);
        lights(g, l, w);
    }

    private static void fireEngine(Graphics2D g, double l, double w, boolean flash) {
        wheels(g, l, w, 0.15, 0.8);
        box(g, new Color(0xD11A2A), -l, l, w, 0.7);
        box(g, GLASS, -l * 0.13, l * 0.09, w * 0.82, 0.3);
        // The ladder.
        g.setColor(new Color(0xE6E9ED));
        g.setStroke(new BasicStroke(0.3f));
        g.draw(new Rectangle2D.Double(-l * 0.95, -w * 0.18, l * 0.68, w * 0.36));
        for (int i = 1; i < 8; i++) {
            double x = -l * 0.95 + l * 0.68 * i / 8;
            g.draw(new Line2D.Double(x, -w * 0.18, x, w * 0.18));
        }
        beacons(g, -l * 0.2, w, flash);
        lights(g, l, w);
    }

    private static void beacons(Graphics2D g, double x, double w, boolean flash) {
        Color red = new Color(0xFF2D3F);
        Color blue = new Color(0x2E7BFF);
        g.setColor(flash ? red : blue);
        g.fill(new Ellipse2D.Double(x - 0.6, -w * 0.42, 1.2, 1.2));
        g.setColor(flash ? blue : red);
        g.fill(new Ellipse2D.Double(x - 0.6, w * 0.42 - 1.2, 1.2, 1.2));
    }

    private static void wheels(Graphics2D g, double l, double w, double front, double back) {
        for (double at : new double[] {front, back}) box(g, TYRE, -l * at - 0.6, 1.2, w + 0.5, 0.2);
    }

    private static void lights(Graphics2D g, double l, double w) {
        for (int side = -1; side <= 1; side += 2) {
            box(g, HEADLIGHT, -0.45, 0.4, w * 0.2, 0, side * w * 0.32);
            box(g, TAIL_LIGHT, -l + 0.05, 0.35, w * 0.2, 0, side * w * 0.32);
        }
    }

    private static void box(Graphics2D g, Color color, double x, double length, double width, double corner) {
        box(g, color, x, length, width, corner, 0);
    }

    private static void box(Graphics2D g, Color color, double x, double length, double width,
                            double corner, double y) {
        g.setColor(color);
        g.fill(new RoundRectangle2D.Double(x, y - width / 2, length, width, corner, corner));
    }

    /** The same drawing as a Swing icon, for the key under the map. */
    static Icon asIcon(VehicleType type) {
        double scale = 4;
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics graphics, int x, int y) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.translate(x + getIconWidth() - 1, y + getIconHeight() / 2.0);
                g.scale(scale, scale);
                draw(g, type, 3, true);
                g.dispose();
            }

            @Override
            public int getIconWidth() {
                return (int) (length(type) * scale) + 2;
            }

            @Override
            public int getIconHeight() {
                return 22;
            }
        };
    }
}

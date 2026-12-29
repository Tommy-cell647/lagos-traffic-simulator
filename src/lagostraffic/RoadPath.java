package lagostraffic;

import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/** The centre line of a road as a smooth curve, measured in metres. */
final class RoadPath {
    private static final int SAMPLES = 60;

    private final List<Point2D> points = new ArrayList<>();
    private final List<Double> distances = new ArrayList<>();
    private Rectangle2D bounds;

    private RoadPath(Point2D start) {
        points.add(start);
        distances.add(0.0);
    }

    /** A curve that leaves the start in one direction and arrives in another. */
    static RoadPath curve(Point2D start, Direction leaving, Point2D end, Direction arriving, double bend) {
        RoadPath path = new RoadPath(start);
        path.curveTo(leaving, end, arriving, bend);
        return path;
    }

    void curveTo(Direction leaving, Point2D end, Direction arriving, double bend) {
        Point2D start = points.get(points.size() - 1);
        double x1 = start.getX() + leaving.dx * bend;
        double y1 = start.getY() + leaving.dy * bend;
        double x2 = end.getX() - arriving.dx * bend;
        double y2 = end.getY() - arriving.dy * bend;
        for (int i = 1; i <= SAMPLES; i++) {
            double t = (double) i / SAMPLES;
            double u = 1 - t;
            double a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t, d = t * t * t;
            Point2D point = new Point2D.Double(
                a * start.getX() + b * x1 + c * x2 + d * end.getX(),
                a * start.getY() + b * y1 + c * y2 + d * end.getY());
            distances.add(length() + point.distance(points.get(points.size() - 1)));
            points.add(point);
        }
    }

    double length() {
        return distances.get(distances.size() - 1);
    }

    /** Direction of travel in radians at a distance along the road. */
    double angleAt(double distance) {
        int i = segment(distance);
        Point2D a = points.get(i);
        Point2D b = points.get(i + 1);
        return Math.atan2(b.getY() - a.getY(), b.getX() - a.getX());
    }

    /** The point at a distance along the road, moved sideways to the driver's right. */
    Point2D pointAt(double distance, double right) {
        int i = segment(distance);
        Point2D a = points.get(i);
        Point2D b = points.get(i + 1);
        double share = (distance - distances.get(i)) / (distances.get(i + 1) - distances.get(i));
        double angle = angleAt(distance);
        return new Point2D.Double(
            a.getX() + (b.getX() - a.getX()) * share - Math.sin(angle) * right,
            a.getY() + (b.getY() - a.getY()) * share + Math.cos(angle) * right);
    }

    Rectangle2D bounds() {
        if (bounds == null) bounds = line(0).getBounds2D();
        return bounds;
    }

    /** The whole line, moved sideways, ready to draw. */
    Path2D line(double right) {
        Path2D line = new Path2D.Double();
        for (int i = 0; i < points.size(); i++) {
            Point2D p = pointAt(distances.get(i), right);
            if (i == 0) line.moveTo(p.getX(), p.getY());
            else line.lineTo(p.getX(), p.getY());
        }
        return line;
    }

    private int segment(double distance) {
        int low = 0;
        int high = distances.size() - 2;
        while (low < high) {
            int middle = (low + high + 1) / 2;
            if (distances.get(middle) <= distance) low = middle;
            else high = middle - 1;
        }
        return low;
    }
}

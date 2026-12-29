package lagostraffic;

import java.util.ArrayList;
import java.util.List;

/** Which part of the map is on screen. Both maps share one, so they always match. */
final class MapView {
    static final double CLOSE_UP = 1.9;
    private static final double SMALLEST = 0.3;
    private static final double LARGEST = 8;

    private double centreX;
    private double centreY;
    /** Pixels per metre, or 0 to fit the whole map. */
    private double scale;
    private final List<Runnable> listeners = new ArrayList<>();

    void onChange(Runnable listener) {
        listeners.add(listener);
    }

    double centreX() {
        return scale == 0 ? RoadNetwork.WIDTH / 2 : centreX;
    }

    double centreY() {
        return scale == 0 ? RoadNetwork.HEIGHT / 2 : centreY;
    }

    double scaleFor(int width, int height) {
        return scale == 0 ? Math.min(width / RoadNetwork.WIDTH, height / RoadNetwork.HEIGHT) : scale;
    }

    void showAll() {
        scale = 0;
        changed();
    }

    void show(double x, double y, double newScale) {
        centreX = Math.max(0, Math.min(RoadNetwork.WIDTH, x));
        centreY = Math.max(0, Math.min(RoadNetwork.HEIGHT, y));
        scale = Math.max(SMALLEST, Math.min(LARGEST, newScale));
        changed();
    }

    private void changed() {
        listeners.forEach(Runnable::run);
    }
}

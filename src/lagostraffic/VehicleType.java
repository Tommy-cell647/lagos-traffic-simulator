package lagostraffic;

import java.awt.Color;

/**
 * The Lagos traffic mix. "pcu" is the passenger-car unit: how much road the
 * vehicle uses compared with one car. Occupancy figures are assumptions.
 */
enum VehicleType {
    CAR("Car", 4.5, 1.0, 1.0, 1.6, 2, new Color(0xD5DCE6)),
    DANFO("Danfo", 5.5, 1.2, 1.0, 1.5, 14, new Color(0xFFC400)),
    KEKE("Keke", 3.0, 0.6, 0.75, 1.2, 3, new Color(0x4FC38A)),
    BRT_BUS("BRT bus", 12.0, 2.5, 0.9, 1.0, 60, new Color(0x4D9BFF)),
    TRUCK("Truck", 12.0, 2.5, 0.8, 0.8, 1, new Color(0xA98B74)),
    AMBULANCE("Ambulance", 6.0, 1.3, 1.3, 2.2, 3, new Color(0xFF3B6B)),
    FIRE_ENGINE("Fire engine", 9.0, 2.0, 1.2, 1.6, 6, new Color(0xFF3B6B));

    final String label;
    final double length;
    final double pcu;
    final double speedFactor;
    final double acceleration;
    final int people;
    final Color color;

    VehicleType(String label, double length, double pcu, double speedFactor,
                double acceleration, int people, Color color) {
        this.label = label;
        this.length = length;
        this.pcu = pcu;
        this.speedFactor = speedFactor;
        this.acceleration = acceleration;
        this.people = people;
        this.color = color;
    }

    boolean isEmergency() {
        return this == AMBULANCE || this == FIRE_ENGINE;
    }
}

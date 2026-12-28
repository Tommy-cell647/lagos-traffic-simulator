package lagostraffic;

/** Decides when a junction should change phase. Called on every step while a light is green. */
interface SignalController {
    void control(Junction junction, double now);
}

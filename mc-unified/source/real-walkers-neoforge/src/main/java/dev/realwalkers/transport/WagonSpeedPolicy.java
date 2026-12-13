package dev.realwalkers.transport;

/** Blocks/tick. Keep the crawl gear unchanged and the high gear below either ridden horse. */
public final class WagonSpeedPolicy {
    private WagonSpeedPolicy() {}
    public static double perGear(double stock, int gear, double leftHorse, double rightHorse) {
        if (gear != 2 || !Double.isFinite(leftHorse) || !Double.isFinite(rightHorse)
                || leftHorse <= 0.0 || rightHorse <= 0.0) return stock;
        double slowerHorsePerTick = Math.min(leftHorse, rightHorse) * 43.17 / 20.0;
        return Math.min(8.0 / 20, 0.90 * slowerHorsePerTick) / gear;
    }
}

package dev.realwalkers.worldgen;

/** Local relief and footprint for an opt-in region generator; never writes a chunk. */
public record ActiveVolcanoProfile(int centerX, int centerZ, int radius, int rise,
                                   double outletRadians) {
    public static final int SAMPLE_RADIUS = 448;
    public static final int SAMPLE_RISE = 240;

    public enum Zone { OUTSIDE, FOOT, FLANK, RIM, CALDERA, CALDERA_LAKE, LAVA_CHANNEL }
    public record Column(int rise, Zone zone) {}

    public ActiveVolcanoProfile {
        if (radius < 256 || rise < 96 || rise > 280 || !Double.isFinite(outletRadians)) {
            throw new IllegalArgumentException("Expected a broad, bounded volcano");
        }
        outletRadians = Math.IEEEremainder(outletRadians, 2 * Math.PI);
    }

    public Column at(int x, int z) {
        double dx = x - (double) centerX, dz = z - (double) centerZ;
        double r = Math.hypot(dx, dz) / radius;
        if (r >= 1) return new Column(0, Zone.OUTSIDE);

        double theta = r == 0 ? outletRadians : Math.atan2(dz, dx);
        if (r < 0.14) return new Column((int) Math.round(0.59 * rise), Zone.CALDERA_LAKE);
        if (r < 0.19) {
            return new Column((int) Math.round(rise * blend(0.59, 0.67, (r - 0.14) / 0.05)),
                    Zone.CALDERA);
        }

        // A single visible breach in the rim. The centerline wanders gently downhill.
        double t = (r - 0.19) / 0.81;
        double slope = 1.0 - smooth(t);
        double phase = outletRadians + 0.17 * Math.sin(4.5 * t);
        double angle = Math.abs(Math.IEEEremainder(theta - phase, 2 * Math.PI));
        double across = angle * r * radius;
        double bank = 1.0 - smooth((across - 5.0) / 17.0);
        double sourceBed = 0.67 * rise;
        double cone = rise * slope * (0.96 + 0.04 * Math.cos(5.0 * theta) * t);
        double terrace = (1.0 - smooth(t)) * sourceBed;
        double rimBlend = smooth((r - 0.19) / 0.04);
        double undisturbed = blend(0.67 * rise, cone, rimBlend);
        int y = (int) Math.round(blend(undisturbed, Math.min(undisturbed, terrace), bank));
        if (across <= 5.0 && r < 0.76) return new Column(y, Zone.LAVA_CHANNEL);
        if (r < 0.27) return new Column(y, Zone.RIM);
        if (r < 0.71) return new Column(y, Zone.FLANK);
        return new Column(y, Zone.FOOT);
    }

    private static double smooth(double t) {
        double n = Math.max(0.0, Math.min(1.0, t));
        return n * n * (3.0 - 2.0 * n);
    }

    private static double blend(double a, double b, double t) {
        return a + (b - a) * t;
    }
}

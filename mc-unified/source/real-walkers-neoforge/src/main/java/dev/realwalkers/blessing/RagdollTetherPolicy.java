package dev.realwalkers.blessing;

/** Server-authoritative slack and limited tension; no force when the rope is slack. */
public final class RagdollTetherPolicy {
    public static final double ATTACH_REACH = 5.75;
    public static final double SLACK = 2.75;
    public static final double BREAK = 10;
    public static final int PER_HOLDER = 8;
    private RagdollTetherPolicy() {}

    public static boolean canAttach(double reach, int held) {
        return Double.isFinite(reach) && reach >= 0 && reach <= ATTACH_REACH
            && held >= 0 && held < PER_HOLDER;
    }

    public static boolean mustRelease(double separation) {
        return !Double.isFinite(separation) || separation < 0 || separation > BREAK;
    }

    /** Signed radial motion (positive toward the holder) reduces tension. Never pushes. */
    public static double deltaSpeed(double separation, double velocityToward) {
        if (mustRelease(separation) || separation <= SLACK || !Double.isFinite(velocityToward)) return 0;
        return Math.clamp((separation - SLACK) * .28 - velocityToward * .055, 0, .55);
    }
}

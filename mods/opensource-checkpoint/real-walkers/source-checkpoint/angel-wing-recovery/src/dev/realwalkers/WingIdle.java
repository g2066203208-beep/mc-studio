package dev.realwalkers;

/** Ground-idle additive motion. Runs only for visible wings, using render time, not a server task. */
final class WingIdle {
    private WingIdle() {}
    static float weight(boolean eligible, float stride, float airborneBlend) {
        if (!eligible) return 0;
        float x = Math.max(0, Math.min(1, (stride - .028f) / .14f));
        return (1 - x*x*(3 - 2*x)) * (1 - Math.max(0, Math.min(1, airborneBlend)));
    }
    static float phase(float ageTicks, int actorId) {
        return ageTicks * .088f + Math.floorMod(actorId, 19) * .29f;
    }
    private static float wave(float phase, int wing, boolean root) {
        return phase - (wing / 2) * .34f - (root ? 0 : .62f);
    }
    private static float side(int wing) { return (wing & 1) == 0 ? -1 : 1; }
    static float sweep(float phase, float amount, int wing, boolean root) {
        return side(wing) * amount * (root ? .112f : .054f) * (float)Math.sin(wave(phase, wing, root));
    }
    static float lift(float phase, float amount, int wing, boolean root) {
        return side(wing) * amount * (root ? .064f : .046f) * (float)Math.cos(wave(phase, wing, root) - .31f);
    }
}

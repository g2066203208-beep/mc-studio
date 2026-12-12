import dev.realwalkers.worldgen.AbyssBasinProfile;

public final class AbyssBasinProfileCheck {
    private static void eq(int actual, int expected) {
        if (actual != expected) throw new AssertionError(actual + " != " + expected);
    }

    public static void main(String[] args) {
        var p = new AbyssBasinProfile(1000, -200, 800, 400);
        eq(p.targetFloor(1000, -200, 62, 42, -320, true), -278);
        eq(p.targetFloor(1288, -200, 62, 42, -320, true), -148);
        eq(p.targetFloor(1608, -200, 62, 42, -320, true), 2);
        eq(p.targetFloor(1799, -200, 62, 42, -320, true), 42);
        eq(p.targetFloor(1800, -200, 62, 42, -320, true), 42);
        eq(p.targetFloor(1000, -200, 62, 42, -64, true), -48);
        eq(p.targetFloor(1000, -200, 62, 42, -320, false), 42);
        eq(p.targetFloor(1000, -200, 62, 72, -320, true), 72);
        eq(p.targetFloor(1000, -200, 62, -310, -320, true), -310);
        eq(p.targetFloor(Integer.MIN_VALUE, -200, 62, 42, -320, true), 42);
        if (AbyssBasinProfile.hasRequiredDepth(62, -64)
                || !AbyssBasinProfile.hasRequiredDepth(62, -320)) {
            throw new AssertionError("Depth capacity must include bedrock clearance");
        }
        int last = -278;
        for (int x = 1001; x <= 1800; x++) {
            int floor = p.targetFloor(x, -200, 62, 42, -320, true);
            if (floor < last || floor - last > 2) {
                throw new AssertionError("Unexpected shelf discontinuity at " + x);
            }
            last = floor;
        }
        System.out.println("AbyssBasinProfile: offshore, depth limits and 800-column ramp passed");
    }
}

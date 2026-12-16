package dev.realwalkers.camp;
import static dev.realwalkers.camp.NightCampClock.Stage.*;
public final class NightCampClockCheck {
    private static void expect(NightCampClock.Stage actual, NightCampClock.Stage expected) {
        if (actual != expected) throw new AssertionError(actual + " should be " + expected);
    }
    public static void main(String[] args) {
        expect(NightCampClock.stage(11199, null, false, false, false), TRAVEL);
        expect(NightCampClock.stage(11200, null, false, false, false), SET_UP);
        expect(NightCampClock.stage(12999, 0L, true, false, false), SET_UP);
        expect(NightCampClock.stage(13000, 0L, true, false, false), PRAY);
        expect(NightCampClock.stage(13900, 0L, true, true, false), SUPPER);
        expect(NightCampClock.stage(15999, 0L, true, true, true), SOCIAL);
        expect(NightCampClock.stage(16000, 0L, true, true, true), SLEEP_ON_GROUND);
        expect(NightCampClock.stage(23999, 0L, true, true, false), SLEEP_ON_GROUND);
        expect(NightCampClock.stage(24000, 0L, true, true, true), PACK_UP);
        expect(NightCampClock.stage(24001, null, false, false, false), TRAVEL);
        expect(NightCampClock.stage(40000, null, false, false, false), TRAVEL);
        System.out.println("11 schedule assertions passed");
    }
}

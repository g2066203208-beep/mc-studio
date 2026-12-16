package dev.realwalkers.camp;

/** Time policy only. The camp host owns navigation, real items, wards and NPC pose. */
public final class NightCampClock {
    public static final long DAY = 24_000, DUSK = 11_200, NIGHT = 13_000, BEDTIME = 16_000;
    public enum Stage { TRAVEL, SET_UP, PRAY, SUPPER, SOCIAL, SLEEP_ON_GROUND, PACK_UP }
    private NightCampClock() {}
    public static long campDay(long worldTime) { return Math.floorDiv(worldTime, DAY); }
    public static Stage stage(long worldTime, Long activeCampDay, boolean campReady,
                              boolean prayerDone, boolean mealDone) {
        long day = campDay(worldTime);
        long phase = Math.floorMod(worldTime, DAY);
        if (activeCampDay != null && activeCampDay != day) return Stage.PACK_UP;
        if (phase < DUSK) return activeCampDay == null ? Stage.TRAVEL : Stage.PACK_UP;
        if (activeCampDay == null && phase >= BEDTIME) return Stage.TRAVEL;
        if (!campReady || phase < NIGHT) return Stage.SET_UP;
        if (!prayerDone) return Stage.PRAY;
        if (!mealDone && phase < BEDTIME) return Stage.SUPPER;
        return phase < BEDTIME ? Stage.SOCIAL : Stage.SLEEP_ON_GROUND;
    }
}

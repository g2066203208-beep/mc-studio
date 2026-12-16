package dev.realwalkers.encounter;

/** Pure rules for eligibility and in-game interaction; caller supplies a verified arrest grant. */
final class RestraintPolicy {
    static final long MAX_GRANT_TICKS = 200;
    static final double MAX_DISTANCE_SQ = 3.25 * 3.25;

    private RestraintPolicy() {}

    static boolean mayTouch(boolean sameLevel, boolean able, boolean visible, double distanceSq) {
        return sameLevel && able && visible && distanceSq >= 0 && distanceSq <= MAX_DISTANCE_SQ;
    }

    static boolean active(long now, long expires) {
        return now >= 0 && expires > now && expires - now <= MAX_GRANT_TICKS;
    }
}

package dev.realwalkers.encounter;

import java.util.List;
import java.util.UUID;

final class PrisonerRescuePolicy {
    static final double REACH=3.25;
    static final double MAX_VISIBLE_LINK=5.0;
    private PrisonerRescuePolicy() {}
    static boolean allowed(boolean alive, boolean spectator, boolean sneaking, boolean empty,
                           boolean mainHand, boolean lineOfSight, double distanceSq) {
        return alive && !spectator && sneaking && empty && mainHand && lineOfSight
            && Double.isFinite(distanceSq) && distanceSq>=0 && distanceSq<=REACH*REACH;
    }
    static boolean removeOne(List<UUID> ordered,UUID target) {
        return target!=null && ordered.remove(target);
    }
    static int visualPointBudget(double distance) {
        if (!Double.isFinite(distance) || distance<=.20 || distance>MAX_VISIBLE_LINK) return 0;
        return Math.clamp((int)Math.ceil(distance*4), 3, 10);
    }
}

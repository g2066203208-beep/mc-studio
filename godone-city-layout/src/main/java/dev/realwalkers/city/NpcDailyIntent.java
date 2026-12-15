package dev.realwalkers.city;

import java.util.UUID;

/** Pure, deterministic decision policy, separate from navigation and Minecraft weather. */
final class NpcDailyIntent {
    static final int PERIOD=40;
    static final double REACH=12;
    enum Role { FOOT_TRAVELER, DRIVER, PATROL }
    enum Intent { ROUTE, SEEK_SHELTER, WAIT_DRY }
    private NpcDailyIntent() {}
    static boolean due(UUID id,long tick){
        return Math.floorMod(tick,PERIOD)==Math.floorMod(id.hashCode(),PERIOD);
    }
    static Intent choose(Role role, boolean actualRainHere, boolean rainRemains,
                         boolean approvedShelter, boolean settled, boolean underThreat){
        if(role!=Role.FOOT_TRAVELER||!approvedShelter||underThreat||!rainRemains)return Intent.ROUTE;
        if(settled)return Intent.WAIT_DRY;
        return actualRainHere?Intent.SEEK_SHELTER:Intent.ROUTE;
    }
}

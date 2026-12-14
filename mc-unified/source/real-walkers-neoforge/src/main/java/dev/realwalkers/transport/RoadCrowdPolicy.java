package dev.realwalkers.transport;

import java.util.UUID;

/** Pure, stable personal gait and local formation choices. Dimensions are in blocks. */
public final class RoadCrowdPolicy {
    public record Gait(double pace, double shoulder, int segment, int cooldown) {}
    private RoadCrowdPolicy(){}
    public static Gait gait(UUID actor){
        long h=actor.getMostSignificantBits()^Long.rotateLeft(actor.getLeastSignificantBits(),19);
        h=(h^(h>>>30))*0xBF58476D1CE4E5B9L;
        h=(h^(h>>>27))*0x94D049BB133111EBL;
        h^=h>>>31;
        return new Gait(.76+((h>>>8)&255)/255.0*.16,2.8+((h>>>19)&31)/31.0*.55,
            8+(int)(h&3), 15+(int)((h>>>25)&7));
    }
    /** Outer pocket for second walker when side-by-side fits; otherwise file behind. */
    public static boolean paired(boolean companion, boolean broadShoulder, double companionDistance){
        return companion&&broadShoulder&&companionDistance>=1.35&&companionDistance<=7;
    }
    public static int hop(Gait gait, int gap, boolean file){
        if(!file)return gait.segment();
        if(gap<=2)return 0;
        return Math.min(gait.segment(),gap-1);
    }
    public static double pace(Gait gait, double leaderPace, boolean sideBySide, double gap){
        if(sideBySide)return .70*leaderPace+.30*gait.pace();
        if(gap<3)return gait.pace()*.84;
        if(gap<9||gap>16)return gait.pace();
        return Math.min(.94,gait.pace()*1.06);
    }
}

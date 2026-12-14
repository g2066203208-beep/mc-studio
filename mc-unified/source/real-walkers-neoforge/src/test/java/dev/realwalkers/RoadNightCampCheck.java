package dev.realwalkers;

public final class RoadNightCampCheck {
    public static void main(String[] args) {
        long[] daytime={0,12999,23000,23999,24_000,48_060};
        long[] atNight={13_000,18_000,22_999,37_000,-1000-1};
        for(long t:daytime)if(RoadNightCamp.night(t))throw new AssertionError("day "+t);
        for(long t:atNight)if(!RoadNightCamp.night(t))throw new AssertionError("night "+t);
        for(var relation:Social.Relation.values()) {
            boolean expect=relation!=Social.Relation.AVOID;
            if(RoadNightCamp.compatible(relation,false)!=expect||RoadNightCamp.compatible(relation,true))
                throw new AssertionError(relation);
        }
        System.out.println("Godone night camp: dusk/dawn/multi-day clocks and truce/hostile/threat pairing gates passed.");
    }
}

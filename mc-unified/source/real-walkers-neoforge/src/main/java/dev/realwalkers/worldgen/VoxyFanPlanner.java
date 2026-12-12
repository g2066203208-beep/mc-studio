package dev.realwalkers.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Budgeted coverage of the visible horizontal sector, not a one-dimensional fly line. */
public final class VoxyFanPlanner {
    public static final int MAX_RADIUS=32, HEADING_COUNT=16;
    public record Target(int x,int z) {}
    private record Candidate(Target target,int distanceSquared,double sideways) {}
    private VoxyFanPlanner() {}

    public static int heading(float yaw) {
        return Math.floorMod(Math.round(yaw*HEADING_COUNT/360f),HEADING_COUNT);
    }
    /**
     * Skip the square already supplied by normal Minecraft view distance. Build a
     * radial sector with 55 degrees on each side; the extra margin accounts for
     * heading quantization. The caller sends this continuously in small batches.
     */
    public static List<Target> plan(int nearRadius,int farRadius,int heading) {
        if(nearRadius<1||farRadius<=nearRadius||farRadius>MAX_RADIUS||heading<0||heading>=HEADING_COUNT)
            throw new IllegalArgumentException("invalid Voxy fan bounds");
        double angle=heading*2*Math.PI/HEADING_COUNT, dx=-Math.sin(angle), dz=Math.cos(angle);
        double cone=Math.cos(Math.toRadians(55));
        var found=new ArrayList<Candidate>();
        for(int x=-farRadius;x<=farRadius;x++) for(int z=-farRadius;z<=farRadius;z++) {
            int r2=x*x+z*z;
            if(Math.max(Math.abs(x),Math.abs(z))<=nearRadius || r2>farRadius*farRadius) continue;
            if(x*dx+z*dz<Math.sqrt(r2)*cone) continue;
            found.add(new Candidate(new Target(x,z),r2,Math.abs(x*dz-z*dx)));
        }
        found.sort(Comparator.comparingInt(Candidate::distanceSquared).thenComparingDouble(Candidate::sideways)
            .thenComparingInt(c->c.target.x).thenComparingInt(c->c.target.z));
        return found.stream().map(Candidate::target).toList();
    }
}

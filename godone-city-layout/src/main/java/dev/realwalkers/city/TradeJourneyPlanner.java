package dev.realwalkers.city;

import java.util.*;
import java.util.function.Predicate;

/** Mounted commercial-road trip, measured from one gate to the other in simulation ticks. */
public final class TradeJourneyPlanner {
    private TradeJourneyPlanner() {}
    public static final int DAY_TICKS = 24000;
    public record Rules(double horseBlocksPerSecond, int daylightTicks, int riseTicks, int turnTicks) {
        public Rules {
            if (!(horseBlocksPerSecond >= .25 && horseBlocksPerSecond <= 32)
                || daylightTicks < 1 || daylightTicks >= DAY_TICKS || riseTicks < 0 || turnTicks < 0)
                throw new IllegalArgumentException("Invalid mounted-speed calibration");
        }
    }
    /** Lower median chooses a real measured horse; no assumed or synthetic distribution. */
    public static double representativeHorseSpeed(Collection<Double> measured) {
        if(measured.size()<3)throw new IllegalArgumentException("Measure at least three distinct adult horses");
        var sorted=measured.stream().mapToDouble(v->v).sorted().toArray();
        for(double v:sorted)if(!Double.isFinite(v)||v<.25||v>32)
            throw new IllegalArgumentException("Invalid measured horse speed");
        return sorted[(sorted.length-1)/2];
    }

    public record Journey(RoadSurfacePlanner.Point firstStop, RoadSurfacePlanner.Point secondStop,
                          long travelTicks, long arrivalTick) {}

    public static Optional<Journey> plan(List<RoadSurfacePlanner.Step> path, Rules rules,
                                         Predicate<RoadSurfacePlanner.Step> safeOvernight) {
        if (path.size() < 4) return Optional.empty();
        long[] tick = new long[path.size()];
        int lastDx=0, lastDz=0;
        boolean changesHeading=false;
        for (int i=1; i<path.size(); i++) {
            var a=path.get(i-1); var b=path.get(i);
            long dx=(long)b.point().x()-a.point().x(), dz=(long)b.point().z()-a.point().z();
            long rise=Math.abs((long)b.y()-a.y());
            if (Math.abs(dx)+Math.abs(dz)!=1 || rise>1) return Optional.empty();
            boolean bend=i>1 && (dx!=lastDx || dz!=lastDz);
            changesHeading|=bend;
            tick[i]=tick[i-1]+(long)Math.ceil(20*Math.hypot(1,rise)/rules.horseBlocksPerSecond())
                +rise*rules.riseTicks()+(bend?rules.turnTicks():0);
            lastDx=(int)dx; lastDz=(int)dz;
        }
        if(!changesHeading)return Optional.empty(); // Do not invent a bend to pass.
        int day=rules.daylightTicks();
        long total=tick[tick.length-1];
        // Two mandatory nights must be justified by travel, not optional waits or detours.
        if (total<=2L*day || total>3L*day) return Optional.empty();
        var bays=new ArrayList<Integer>();
        for (int i=1;i<tick.length-1;i++)
            if ((tick[i]<=day || tick[i]>=total-day) && safeOvernight.test(path.get(i))) bays.add(i);
        int j=bays.size()-1;
        for (int i=bays.size()-1;i>=0;i--) {
            int first=bays.get(i);
            if (tick[first]>day) continue;
            while (j>i && tick[bays.get(j)]>tick[first]+day) j--;
            if (j<=i || tick[bays.get(j)]<total-day) continue;
            int second=bays.get(j);
            return Optional.of(new Journey(path.get(first).point(),path.get(second).point(),
                total,2L*DAY_TICKS+total-tick[second]));
        }
        return Optional.empty();
    }
}

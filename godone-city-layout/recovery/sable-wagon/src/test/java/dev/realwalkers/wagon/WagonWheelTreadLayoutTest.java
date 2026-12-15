package dev.realwalkers.wagon;

public final class WagonWheelTreadLayoutTest {
    public static void main(String[] ignored) {
        var t = WagonWheelTreadLayout.xAbuttingTread(.12, .5, .5, .22);
        check(t.size() == 22, "22 non-overlapping strips");
        for(int i=1; i<t.size(); i++) check(t.get(i-1).hiZ() == t.get(i).loZ(), "continuous stripes");
        double min = Double.MAX_VALUE, max = 0;
        for(int i = 0; i < 7200; i++){
            double angle = 2 * Math.PI * i / 7200;
            double y = Math.sin(angle), z=Math.cos(angle);
            double support = Double.NEGATIVE_INFINITY;
            for(var b : t) {
                support = Math.max(support, y*((y >= 0 ? b.hiY() : b.loY())-.5) + z*((z >= 0 ? b.hiZ() : b.loZ())-.5));
            }
            min = Math.min(min, support);max = Math.max(max,support);
        }
        check(min > WagonWheelTreadLayout.RAW_GEAR_SQUARE_CIRCUMRADIUS + .18, "wheel teeth visual do not govern support");
        check(max <= .90000001 && max-min < .008, "axis-aligned peak-to-peak support ripple < .008 blocks");
        System.out.printf("PASS geometry only: %d AABBs, sampled support %.8f–%.8f, ripple %.8f blocks%n",t.size(),min,max,max-min);
    }
    static void check(boolean ok, String message){ if(!ok) throw new AssertionError(message); }
}

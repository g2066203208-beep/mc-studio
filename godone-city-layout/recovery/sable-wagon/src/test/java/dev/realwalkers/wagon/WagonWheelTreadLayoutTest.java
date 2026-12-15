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
        for(boolean left:new boolean[]{true,false}){
            var tiles=WagonWheelTreadLayout.partitionYZ(left);
            check(tiles.size()==9,"true wheel extends into all nine Y/Z neighbouring cells");
            double minSupport=Double.POSITIVE_INFINITY,maxSupport=0;
            for(var cell:tiles)for(var b:cell.localBoxes())
                check(b.loX()>=0&&b.loY()>=0&&b.loZ()>=0&&b.hiX()<=1&&b.hiY()<=1&&b.hiZ()<=1,"native cell never clips collider extents");
            for(int i=0;i<7200;i++){
                var alpha=2*Math.PI*i/7200;double y=Math.sin(alpha),z=Math.cos(alpha),best=0;
                for(var cell:tiles)for(var b:cell.localBoxes())
                    best=Math.max(best,y*(cell.y()+(y>=0?b.hiY():b.loY())-.5)+z*(cell.z()+(z>=0?b.hiZ():b.loZ())-.5));
                minSupport=Math.min(minSupport,best);maxSupport=Math.max(maxSupport,best);
            }
            check(Math.abs(minSupport-min)<1e-10 && Math.abs(maxSupport-max)<1e-10,"tiled original wheel silhouette");
        }
        System.out.printf("PASS 9 cells per wheel bounded to [0,1], matched geometry: %d AABBs, sampled support %.8f–%.8f, ripple %.8f blocks%n",t.size(),min,max,max-min);
    }
    static void check(boolean ok, String message){ if(!ok) throw new AssertionError(message); }
}

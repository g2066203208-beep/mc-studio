package dev.realwalkers.wagon;

import java.util.ArrayList;
import java.util.List;

/** Offline collider design only. Not yet registered with Minecraft or part of the live cart. */
public final class WagonWheelTreadLayout {
    public static final double RADIUS = .9;
    public static final int STEPS = 24;
    public static final double RAW_GEAR_SQUARE_CIRCUMRADIUS = Math.sqrt(.5);
    public record Bounds(double loX, double loY, double loZ, double hiX, double hiY, double hiZ) {}
    private WagonWheelTreadLayout() {}
    /** X-axis roller centred on its true wheel axle. Caller must supply the verified axle-local centre. */
    public static List<Bounds> xAbuttingTread(double x, double y, double z, double width) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !(width > 0 && width <= .375))
            throw new IllegalArgumentException("finite center and tread width (0, .375] are required");
        var out = new ArrayList<Bounds>(STEPS - 2);
        for (int strip = 0; strip < STEPS; strip++) {
            double low = -RADIUS * Math.cos(Math.PI * strip / STEPS);
            double high = -RADIUS * Math.cos(Math.PI * (strip + 1) / STEPS);
            double end = Math.max(Math.abs(low), Math.abs(high));
            double halfHeight = Math.sqrt(Math.max(0, RADIUS * RADIUS - end * end));
            if (halfHeight > 1e-9)
                out.add(new Bounds(x-width/2, y-halfHeight, z+low, x+width/2, y+halfHeight, z+high));
        }
        return List.copyOf(out);
    }
    public record Cell(int y,int z,List<Bounds> localBoxes) {}
    /** Encode the same geometric rolling radius using only in-cell local box ranges. */
    public static List<Cell> partitionYZ(boolean left){
        var boxes=xAbuttingTread(left?.11:.89,.5,.5,.22);
        var cells=new ArrayList<Cell>(9);
        for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++){
            var local=new ArrayList<Bounds>();
            for(var a:boxes){
                var y0=Math.max(y,a.loY());var y1=Math.min(y+1,a.hiY());
                var z0=Math.max(z,a.loZ());var z1=Math.min(z+1,a.hiZ());
                if(y1-y0>1e-8&&z1-z0>1e-8)
                    local.add(new Bounds(Math.max(0,a.loX()),y0-y,z0-z,Math.min(1,a.hiX()),y1-y,z1-z));
            }
            if(!local.isEmpty())cells.add(new Cell(y,z,List.copyOf(local)));
        }
        return List.copyOf(cells);
    }
}
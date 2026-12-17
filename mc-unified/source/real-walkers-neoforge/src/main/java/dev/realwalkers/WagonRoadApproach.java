package dev.realwalkers;

import dev.realwalkers.transport.WagonMotionPolicy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The wagon slows at actual registered gate posts and before a bend, not a guessed town center. */
public final class WagonRoadApproach {
    public record Preview(double angle,double distance,double end){}
    private WagonRoadApproach(){}
    public static double gateDistance(Entity vehicle,double dx,double dz){
        double len=Math.hypot(dx,dz);
        if(len<.001)return Double.POSITIVE_INFINITY;
        double ux=dx/len,uz=dz/len,nearest=Double.POSITIVE_INFINITY;
        for(var marker:CityGateGuards.checkpoints()){
            var gate=marker.gate();
            if(Math.abs(gate.getY()-vehicle.getY())>5)continue;
            nearest=Math.min(nearest,WagonMotionPolicy.gateAlong(
                gate.getX()+.5-vehicle.getX(),gate.getZ()+.5-vehicle.getZ(),ux,uz));
        }
        return nearest;
    }
    /** Upcoming angle between smoothed three-node tangents. One-cell texture bends are not switchbacks. */
    public static Preview preview(List<BlockPos> road,int index,Vec3 from){
        int last=road.size()-1;
        if(last<1||index<0||index>last)return new Preview(0,Double.POSITIVE_INFINITY,0);
        var first=road.get(Math.min(last,index+1));
        double distance=Math.hypot(first.getX()+.5-from.x,first.getZ()+.5-from.z);
        double bend=0,where=Double.POSITIVE_INFINITY;
        int low=Math.min(last,index+1),end=Math.min(last,index+16);
        for(int i=low;i<=end;i++){
            var here=road.get(i);
            if(i>low){var prev=road.get(i-1);distance+=Math.hypot(here.getX()-prev.getX(),here.getZ()-prev.getZ());}
            if(i<index+2||i<2||i+2>last)continue;
            var earlier=road.get(i-2);var later=road.get(i+2);
            double ax=here.getX()-earlier.getX(),az=here.getZ()-earlier.getZ();
            double bx=later.getX()-here.getX(),bz=later.getZ()-here.getZ();
            double span=Math.hypot(ax,az)*Math.hypot(bx,bz);
            if(span<.1)continue;
            double degrees=Math.toDegrees(Math.acos(Math.clamp((ax*bx+az*bz)/span,-1,1)));
            if(degrees>23&&degrees/(distance+5)>bend/(where+5)){
                bend=degrees;where=distance;
            }
        }
        return new Preview(bend,where,end==last?distance:Double.POSITIVE_INFINITY);
    }
}

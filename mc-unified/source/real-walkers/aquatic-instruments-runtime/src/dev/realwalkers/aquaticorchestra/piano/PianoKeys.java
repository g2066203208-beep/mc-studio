package dev.realwalkers.aquaticorchestra.piano;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One shared physical keyboard layout for the drawing and world ray test. */
public final class PianoKeys {
    public static final List<Key> KEYS;
    public record Key(int midi,boolean black,AABB bounds) {}
    static {
        var keys=new ArrayList<Key>(88);
        for(int n=PianoChart.MIN;n<=PianoChart.MAX;n++){
            boolean black=!PianoChart.natural(n);
            double x=-(PianoChart.white(n)-25.5)*.034;
            double dx=black?.009:.016;
            keys.add(new Key(n,black,new AABB(x-dx,black?1.015:.98,black?1.05:.94,
                x+dx,black?1.042:1.015,1.18)));
        }
        KEYS=List.copyOf(keys);
    }
    public static double reach(Player p){return Math.min(4,p.blockInteractionRange());}
    public static int pick(Player p,float chartYaw,float lookYaw,float lookPitch) {
        Vec3 eye=p.getEyePosition();
        Vec3 end=eye.add(Vec3.directionFromRotation(lookPitch,lookYaw).scale(reach(p)));
        var block=p.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        double allowed=block.getType()==HitResult.Type.MISS?eye.distanceToSqr(end):eye.distanceToSqr(block.getLocation());
        float rot=chartYaw*Mth.DEG_TO_RAD;
        return pickLocal(eye.subtract(p.position()).yRot(rot),end.subtract(p.position()).yRot(rot),allowed);
    }
    public static int pickLocal(Vec3 from,Vec3 end,double maxDistanceSquared) {
        Key best=null;double d=maxDistanceSquared;
        for(Key k:KEYS){
            var hit=k.bounds().clip(from,end);
            if(hit.isEmpty())continue;
            double dd=from.distanceToSqr(hit.get());
            if(dd<d-1e-7 || (best!=null && Math.abs(dd-d)<1e-7 && k.black()&&!best.black())){
                d=dd;best=k;
            }
        }
        return best==null?-1:best.midi();
    }
    private PianoKeys(){}
}

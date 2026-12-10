package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.api.client.StationView;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.WeakHashMap;

/** Shared render and hitbox motion. Native lid is lifted, moved clear, and placed beside the cup. */
public final class ShakerLidPose {
    private record Motion(boolean target,double at,float from) {}
    private static final WeakHashMap<BlockEntity,Motion> MOTIONS=new WeakHashMap<>();
    public record Offset(float x,float y) {}
    private static float smooth(float x){x=Math.max(0,Math.min(1,x));return x*x*(3-2*x);}
    private static float phase(Motion m,double now){float end=m.target?1:0;return m.from+(end-m.from)*smooth((float)((now-m.at)/.72));}
    public static Offset sample(StationView v){
        var be=v.level().getBlockEntity(v.pos());
        if(be==null)return new Offset(0,0);
        boolean target=v.state().getControl("lid_open")>.5F;
        double now=System.nanoTime()*1e-9;
        Motion m=MOTIONS.get(be);
        if(m==null){m=new Motion(target,now,target?1:0);MOTIONS.put(be,m);}
        else if(m.target!=target){m=new Motion(target,now,phase(m,now));MOTIONS.put(be,m);}
        float t=phase(m,now);
        float x=9*smooth((t-.22F)/.48F);
        float y=3.5F*smooth(t/.22F)-14.5F*smooth((t-.70F)/.30F);
        return new Offset(x,y);
    }
    private ShakerLidPose(){}
}

package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.StationView;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.WeakHashMap;
public final class TeapotLidPose {
    private record Motion(boolean open,double at,float from){}
    private static final WeakHashMap<BlockEntity,Motion> MOTIONS=new WeakHashMap<>();
    public record Pose(float phase,float y,float z,float handle){}
    private static float smooth(float t){t=Math.max(0,Math.min(1,t));return t*t*(3-2*t);}
    private static float phase(Motion m,double now){return m.from+((m.open?1:0)-m.from)*Math.max(0,Math.min(1,(float)((now-m.at)/.9)));}
    public static Pose sample(StationView v){
        var be=v.level().getBlockEntity(v.pos());if(be==null)return new Pose(0,0,0,0);
        boolean open=v.state().getControl("lid_open")>.5F;double now=System.nanoTime()*1e-9;
        Motion m=MOTIONS.get(be);
        if(m==null){m=new Motion(open,now,open?1:0);MOTIONS.put(be,m);}
        else if(m.open!=open){m=new Motion(open,now,phase(m,now));MOTIONS.put(be,m);}
        float t=phase(m,now);
        return new Pose(t,4*smooth((t-.20F)/.23F)-10*smooth((t-.73F)/.27F),-12*smooth((t-.43F)/.30F),82*smooth(t/.20F));
    }
    private TeapotLidPose(){}
}

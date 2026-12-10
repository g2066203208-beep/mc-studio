package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.StationView;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.WeakHashMap;

/** Shared angle for native wooden lid and the scene's moving collision target. */
public final class BarrelLidPose {
    private record Motion(boolean open,double start,float from){}
    private static final WeakHashMap<BlockEntity,Motion> MOTIONS=new WeakHashMap<>();
    private static float phase(Motion m,double now){
        float t=Math.max(0,Math.min(1,(float)((now-m.start)/.85)));
        return m.from+((m.open?107.5F:0)-m.from)*t*t*(3-2*t);
    }
    public static float angle(StationView v){
        var be=v.level().getBlockEntity(v.pos().below(2));
        if(be==null)return 0;
        try{
            boolean open=Boolean.TRUE.equals(be.getClass().getMethod("isOpen").invoke(be));
            double now=System.nanoTime()*1e-9;
            Motion m=MOTIONS.get(be);
            if(m==null){m=new Motion(open,now,open?107.5F:0);MOTIONS.put(be,m);}
            else if(m.open!=open){m=new Motion(open,now,phase(m,now));MOTIONS.put(be,m);}
            return phase(m,now);
        }catch(ReflectiveOperationException e){return 0;}
    }
    private BarrelLidPose(){}
}

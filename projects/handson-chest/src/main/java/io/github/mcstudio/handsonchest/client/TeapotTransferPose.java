package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.api.client.StationView;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.WeakHashMap;

/** Animation is triggered only by a successful native fluid transfer. */
public final class TeapotTransferPose {
    private record Motion(float serial,double start,int kind){}
    private static final WeakHashMap<BlockEntity,Motion> MOTIONS=new WeakHashMap<>();
    public record Sample(int kind,float phase,float arc){}
    public static Sample sample(StationView v){
        var be=v.level().getBlockEntity(v.pos());
        if(be==null)return new Sample(0,1,0);
        float serial=v.state().getControl("transfer_serial");
        double now=System.nanoTime()*1e-9;
        Motion m=MOTIONS.get(be);
        if(m==null){m=new Motion(serial,now-2,0);MOTIONS.put(be,m);}
        else if(m.serial!=serial){m=new Motion(serial,now,(int)v.state().getControl("transfer_kind"));MOTIONS.put(be,m);}
        float t=Math.max(0,Math.min(1,(float)((now-m.start)/1.1)));
        float arc=t>=1?0:(float)Math.sin(Math.PI*t);
        return new Sample(m.kind,t,arc);
    }
    private TeapotTransferPose(){}
}

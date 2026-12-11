package dev.cloudwindow;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import dev.ryanhcode.sable.util.SableNBTUtils;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

import java.util.List;
import java.util.Objects;

@EventBusSubscriber(modid="realwalkers")
public final class SableEmptyCraftRoundTripLab {
    static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("sable_roundtrip_qa");
    static ServerSubLevel craft,blocker;
    static ServerLevel heaven,overworld;
    static int phase,when;
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        if(!Boolean.getBoolean("nativecloud.sableRoundTripQa"))return;
        e.getDispatcher().register(Commands.literal("sableroundtriplab").requires(c->c.hasPermission(2)).executes(c->{
            if(craft!=null)return 0;
            try{
                var srv=c.getSource().getServer();
                heaven=Objects.requireNonNull(srv.getLevel(angelgate.Gate.HEAVEN));overworld=srv.overworld();
                // Vehicles in this private fixture have no seats, passengers, or attached entities.
                craft=SablePlotLab.craft(heaven,new BlockPos(21,121,21),true);
                blocker=SablePlotLab.craft(overworld,new BlockPos(25,145,25),false);
                when=srv.getTickCount()+8;phase=1;return 1;
            }catch(Throwable err){LOG.error("SABLE_RT_FAIL creating fixtures",err);return 0;}
        }));
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(phase==0||e.getServer().getTickCount()<when)return;
        try{
            if(phase==1){
                RigidBodyHandle.of(craft).addLinearAndAngularVelocity(new Vector3d(.42,.31,-.17),new Vector3d(.18,.04,.12));
                var initial=craft;
                if(transfer(craft,overworld,192,true)!=initial)throw new IllegalStateException("rollback did not keep source");
                phase=2;
            }else if(phase==2){
                craft=transfer(craft,overworld,192,false);phase=3;
            }else if(phase==3){
                craft=transfer(craft,heaven,-192,false);phase=0;
                LOG.info("SABLE_RT_COMPLETE no passengers, empty test decks, explicit commands not a physical gate");
            }
            when=e.getServer().getTickCount()+12;
        }catch(Throwable t){phase=0;LOG.error("SABLE_RT_FAIL stage aborted, no promotion",t);}
    }
    private static ServerSubLevel transfer(ServerSubLevel source,ServerLevel target,double dy,boolean abort){
        var from=source.getLevel();var sc=SubLevelContainer.getContainer(from);var dc=SubLevelContainer.getContainer(target);
        var id=source.getUniqueId();var sh=RigidBodyHandle.of(source);
        Vector3d l=new Vector3d(sh.getLinearVelocity()),a=new Vector3d(sh.getAngularVelocity());
        var raw=SubLevelSerializer.toData(source,List.of()).fullTag();
        var check=SablePlotDraft.prepare(raw,SablePlotLab.snapshot(from),SablePlotLab.snapshot(target),dc.getSubLevel(id)!=null,0,dy,0);
        if(!check.stillFree(SablePlotLab.snapshot(target),dc.getSubLevel(id)!=null))throw new IllegalStateException("target changed");
        var init=check.tag();
        var desiredPose=SableNBTUtils.readPose3d(init.getCompound("pose"));
        // Stock save/load below silently damps motion; avoid that path and set live velocity once after construction.
        init.remove("linear_velocity");init.remove("angular_velocity");
        ServerSubLevel newHull=null;
        boolean sourceRemoved=false;
        try{
            newHull=SubLevelSerializer.fullyLoad(target,SubLevelSerializer.fromData(init));
            if(newHull==null||dc.getSubLevel(id)!=newHull)throw new IllegalStateException("destination not loaded");
            var th=RigidBodyHandle.of(newHull);
            th.addLinearAndAngularVelocity(l.sub(th.getLinearVelocity(),new Vector3d()),a.sub(th.getAngularVelocity(),new Vector3d()));
            double linearErr=th.getLinearVelocity().distance(l),angularErr=th.getAngularVelocity().distance(a);
            var pose=newHull.logicalPose();
            double poseErr=pose.position().distance(desiredPose.position());
            double quatAgreement=Math.abs(pose.orientation().dot(desiredPose.orientation()));
            int cargo=countBarrel(SubLevelSerializer.toData(newHull,List.of()).fullTag());
            if(cargo!=17||linearErr>0.001||angularErr>0.001||poseErr>0.001||quatAgreement<.9999)
                throw new IllegalStateException("destination did not preserve state: barrel="+cargo+" linear="+linearErr+" angular="+angularErr+" pose="+poseErr);
            if(abort){
                dc.removeSubLevel(newHull,SubLevelRemovalReason.REMOVED);newHull=null;
                if(sc.getSubLevel(id)!=source||dc.getSubLevel(id)!=null||countBarrel(SubLevelSerializer.toData(source,List.of()).fullTag())!=17)
                    throw new IllegalStateException("target rollback did not preserve source");
                LOG.info("SABLE_RT_ROLLBACK sourceOnly=true barrel=17 stage=before_departure");
                return source;
            }
            sc.removeSubLevel(source,SubLevelRemovalReason.REMOVED);
            sourceRemoved=true;
            if(sc.getSubLevel(id)!=null||dc.getSubLevel(id)!=newHull)
                throw new IllegalStateException("unexpected duplicate or missing final craft");
            LOG.info("SABLE_RT_LEG from={} to={} targetOnly=true barrel={} positionError={} linearError={} angularError={} orientationAgreement={}",
                from.dimension().location(),target.dimension().location(),cargo,poseErr,linearErr,angularErr,quatAgreement);
            return newHull;
        }catch(RuntimeException | Error t){
            // If destination initialization fails, undo it before the next world tick. Never erase the sole copy.
            if(!sourceRemoved&&sc.getSubLevel(id)==source&&dc.getSubLevel(id) instanceof ServerSubLevel partial)
                dc.removeSubLevel(partial,SubLevelRemovalReason.REMOVED);
            throw t;
        }
    }
    private static int countBarrel(CompoundTag root){
        var chunks=root.getCompound("plot").getCompound("chunks");
        for(var key:chunks.getAllKeys()){
            var list=chunks.getCompound(key).getList("block_entities",10);
            for(int i=0;i<list.size();i++)if(list.getCompound(i).getString("id").equals("minecraft:barrel"))
                return list.getCompound(i).getList("Items",10).getCompound(0).getInt("count");
        }
        return -1;
    }
}

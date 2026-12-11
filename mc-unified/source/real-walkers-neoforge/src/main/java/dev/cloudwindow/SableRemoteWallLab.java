package dev.cloudwindow;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

@EventBusSubscriber(modid="realwalkers")
public final class SableRemoteWallLab {
    static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("sable_remote_wall_qa");
    static ServerSubLevel craft;
    static ServerLevel other;
    static int expires,sharedFrames,start;
    static List<BlockPos> blocks=List.of();
    static boolean before,cleared;
    static int wallHits;
    static final ArrayList<BlockPos> targetWall=new ArrayList<>();
    static final dev.ryanhcode.sable.companion.math.Pose3d poseNow=new dev.ryanhcode.sable.companion.math.Pose3d();
    static final ShipPortalSpan.Aperture FLOOR=new ShipPortalSpan.Aperture(ShipPortalSpan.Axis.Y,127.5,-1,
        new ShipPortalSpan.V(0,192,0));
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        if(!Boolean.getBoolean("nativecloud.sableRemoteWallQa"))return;
        e.getDispatcher().register(Commands.literal("sableremotewall").requires(c->c.hasPermission(2)).executes(c->{
            if(craft!=null)return 0;
            try{
                var server=c.getSource().getServer();
                var level=Objects.requireNonNull(server.getLevel(angelgate.Gate.HEAVEN));
                other=server.overworld();
                int glass=0;
                for(int y=124;y<=127;y++)for(int x=19;x<=25;x++)for(int z=19;z<=25;z++){
                    var p=new BlockPos(x,y,z);var state=level.getBlockState(p);
                    if(state.isAir())continue;
                    var name=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
                    if(!name.getNamespace().equals("angel_cloud_gate")&&!name.getPath().contains("glass"))
                        throw new IllegalStateException("unexpected block in fixture aperture: "+name);
                    level.setBlockAndUpdate(p,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());glass++;
                }
                LOG.info("SABLE_REMOTE_WALL_FIXTURE removed {} sky-glass tiles inside the test aperture depth 124-127",glass);
                for(int x=20;x<=24;x++)for(int z=20;z<=24;z++){
                    var p=new BlockPos(x,318,z);
                    if(!other.hasChunkAt(p)||!other.getBlockState(p).isAir())throw new IllegalStateException("remote wall fixture is not empty and loaded: "+p);
                    targetWall.add(p);
                }
                for(var p:targetWall)other.setBlockAndUpdate(p,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                craft=SablePlotLab.craft(level,new BlockPos(22,133,22),false);
                start=server.getTickCount();
                var b=craft.getPlot().getBoundingBox();var local=new ArrayList<BlockPos>();
                for(int x=b.minX();x<=b.maxX();x++)for(int y=b.minY();y<=b.maxY();y++)for(int z=b.minZ();z<=b.maxZ();z++){
                    var p=new BlockPos(x,y,z);if(!level.getBlockState(p).isAir())local.add(p);
                }
                blocks=List.copyOf(local);
                if(blocks.size()!=9)throw new IllegalStateException("expected nine fixture planks");
                expires=server.getTickCount()+140;
                LOG.info("SABLE_REMOTE_WALL_BEGIN original ship governed by native physics, hullBlocks={}",blocks.size());
                return 1;
            }catch(RuntimeException x){expires=0;LOG.error("SABLE_REMOTE_WALL_FAIL",x);return 0;}
        }));
    }
    @SubscribeEvent public static void solver(dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent event){
        if(expires==0||cleared||event.getPhysicsSystem().getLevel()!=craft.getLevel())return;
        try {
            // Rapier writes position and rotation only; retain the Sable plot-space pivot and scale.
            poseNow.set(craft.logicalPose());
            var pose=event.getPhysicsSystem().getPipeline().readPose(craft,poseNow);
            var stop=SableAxisStopBridge.intervene(craft,other,bounds(pose),FLOOR,event.getTimeStep());
            if(!stop.ready())throw new IllegalStateException("target closed for unloaded chunks or sampling limit: "+stop.health());
            if(stop.projectedContacts()>0){
                wallHits++;
                if(wallHits==1)LOG.info("SABLE_REMOTE_WALL_HIT count={} allowed={} nativeStep={}",stop.projectedContacts(),stop.allowedTravel(),event.getTimeStep());
            }
        } catch(RuntimeException error){expires=0;LOG.error("SABLE_REMOTE_WALL_FAIL",error);}
    }
    static List<ShipPortalSpan.Box> bounds(dev.ryanhcode.sable.companion.math.Pose3dc pose){
        var parts=new ArrayList<ShipPortalSpan.Box>();
        for(var b:blocks){
            var low=new Vector3d(Double.POSITIVE_INFINITY);var high=new Vector3d(Double.NEGATIVE_INFINITY);
            for(int x=0;x<2;x++)for(int y=0;y<2;y++)for(int z=0;z<2;z++){
                var p=pose.transformPosition(new Vector3d(b.getX()+x,b.getY()+y,b.getZ()+z));low.min(p);high.max(p);
            }
            parts.add(new ShipPortalSpan.Box(new ShipPortalSpan.V(low.x,low.y,low.z),new ShipPortalSpan.V(high.x,high.y,high.z)));
        }
        return parts;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(expires==0)return;
        if(e.getServer().getTickCount()>=expires){expires=0;LOG.error("SABLE_REMOTE_WALL_FAIL no fully crossing hull sequence");return;}
        try{
            int age=e.getServer().getTickCount()-start;
            if(age==5)dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle.of(craft)
                .addLinearAndAngularVelocity(new Vector3d(0,-1.6,0),new Vector3d());
            var pose=craft.logicalPose();
            var parts=bounds(pose);
            if(!cleared&&wallHits>=12){
                double deepest=parts.stream().mapToDouble(p->p.min().y()).min().orElseThrow();
                if(deepest<126.94||deepest>127.08)throw new IllegalStateException("ship failed to stop at translated face y=127; underside="+deepest);
                for(var p:targetWall)other.setBlockAndUpdate(p,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                cleared=true;
                LOG.info("SABLE_REMOTE_WALL_HELD nativeHullLower={} expected=127.0 wallHits={} remoteBlocksRemoved={}",deepest,wallHits,targetWall.size());
            }
            if(age%10==0)LOG.info("SABLE_REMOTE_WALL_SAMPLE age={} y={} low={} high={}",age,pose.position().y,
                parts.stream().mapToDouble(p->p.min().y()).min().orElseThrow(),parts.stream().mapToDouble(p->p.max().y()).max().orElseThrow());
            var state=ShipPortalSpan.split(craft.getUniqueId(),parts,FLOOR);
            boolean one=SubLevelContainer.getContainer(craft.getLevel()).getSubLevel(state.owner())==craft
                &&SubLevelContainer.getContainer(other).getSubLevel(state.owner())==null;
            if(!one)throw new IllegalStateException("unexpected identity change in geometry probe");
            if(state.target().isEmpty())before=true;
            if(state.straddles()){
                sharedFrames++;
                LOG.info("SABLE_REMOTE_WALL_OVERLAP tick={} fromParts={} toParts={} sourceIsOnlyPhysicsBody={} mayHandOff={}",
                    e.getServer().getTickCount(),state.source().size(),state.target().size(),one,state.mayHandOff());
            }
            if(state.mayHandOff()){
                expires=0;
                if(!before||sharedFrames<2||!cleared)throw new IllegalStateException("did not observe sustained overlap");
                LOG.info("SABLE_REMOTE_WALL_RESULT liveCrossing=true sharedTicks={} onePhysicsBody={} tailClear=true rendererInstalled=false planarDestinationStopPassed=true",sharedFrames,one);
            }
        }catch(RuntimeException x){expires=0;LOG.error("SABLE_REMOTE_WALL_FAIL",x);}
    }
}

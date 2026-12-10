package dev.realwalkers;

import com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity;
import com.simibubi.create.content.kinetics.drill.DrillBlock;
import com.simibubi.create.content.kinetics.drill.DrillBlockEntity;
import com.simibubi.create.foundation.utility.BlockHelper;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Prototype: server-authoritative drilling through real workshop kinetics.
 * Kept opt-in until equipped poses, protected claims and multi-player are tested.
 * It deliberately acts only with a stable standing pose: client-only animation
 * isn't a reliable source for world block break coordinates.
 */
@EventBusSubscriber(modid="realwalkers")
public final class RobotDrilling {
    private static final boolean ENABLED=Boolean.getBoolean("realwalkers.robot.drill");
    private static final boolean TRACE=Boolean.getBoolean("realwalkers.robot.drillTrace");
    private static final TicketType<ChunkPos> DRIVE=TicketType.create(
        "realwalkers_robot_drill",Comparator.comparingLong(ChunkPos::toLong),45);
    private static final Map<ServerPlayer,Run> RUNS=new WeakHashMap<>();
    private static final double FACE_REACH=.16;
    private record Mount(int index,Bounds bounds){}
    private record Bounds(double x,double y,double z,double w,double h,double d){
        double bottom(){return y+h;}
    }
    private static final class Run{
        final Map<Integer,Progress> jobs=new HashMap<>();
        RobotBody.Shape shape;
        List<Mount> mounts=List.of();
        BlockPos origin;
        double bottom;
    }
    private static final class Progress{
        final ServerLevel level;
        final BlockPos pos;
        final BlockState state;
        final int id=BlockBreakingKineticBlockEntity.NEXT_BREAKER_ID.incrementAndGet();
        int stage;
        long next;
        Progress(ServerLevel l,BlockPos p,BlockState s){level=l;pos=p.immutable();state=s;}
        void clear(){level.destroyBlockProgress(id,pos,-1);}
    }
    private RobotDrilling(){}

    private static Bounds bounds(RobotAssembly.Cell c) {
        int group=switch(c.part()){
            case "头部"->0;case "左腿"->4;case "右腿"->5;default->1;
        };
        double x=(c.x()-1)*4,y=24-(c.y()+1)*3,z=-2,w=4,h=3;
        if(group==0){y=(9-c.y())*4-8;h=4;z=-4*c.z();}
        if(group==4)x+=.1;
        if(group==5)x-=.1;
        return new Bounds(x/16,y/16,z/16,w/16,h/16,4d/16);
    }
    static Vec3 worldAxis(Direction face,float bodyYaw) {
        return new Vec3(face.getStepX(),face.getStepY(),face.getStepZ()).yRot((float)Math.toRadians(-bodyYaw));
    }
    private static BlockHitResult hit(ServerPlayer player,Bounds b,double bottom,Direction face) {
        var world=player.serverLevel();
        float yaw=player.yBodyRot;
        var center=new Vec3(b.x+b.w*.5,bottom-b.y-b.h*.5,-b.z-b.d*.5)
            .yRot((float)Math.toRadians(-yaw)).add(player.position());
        var axis=worldAxis(face,yaw);
        double half=switch(face.getAxis()){case X->b.w*.5;case Y->b.h*.5;case Z->b.d*.5;};
        var tip=center.add(axis.scale(half-.01));
        var contact=tip.add(axis.scale(FACE_REACH));
        if(!world.hasChunkAt(BlockPos.containing(tip))||!world.hasChunkAt(BlockPos.containing(contact)))return null;
        return world.clip(new ClipContext(tip,contact,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
    }
    private static void configure(Run run,RobotBody.Shape shape,ServerPlayer p){
        run.jobs.values().forEach(Progress::clear);run.jobs.clear();run.shape=shape;run.origin=null;run.bottom=0;
        var mounts=new ArrayList<Mount>();
        for(int i=0;i<shape.states().length;i++){
            var s=Block.stateById(shape.states()[i]);if(s.isAir())continue;
            var b=bounds(RobotAssembly.CELLS[i]);
            run.bottom=Math.max(run.bottom,b.bottom());
            if(s.getBlock() instanceof DrillBlock)mounts.add(new Mount(i,b));
        }
        run.mounts=List.copyOf(mounts);
        if(!mounts.isEmpty())run.origin=RobotWorkshop.assemblyOrigin(p);
    }
    private static void clear(Run run,int index){var old=run.jobs.remove(index);if(old!=null)old.clear();}
    private static void stop(ServerPlayer p){
        var old=RUNS.remove(p);if(old!=null)old.jobs.values().forEach(Progress::clear);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity() instanceof ServerPlayer p)stop(p);
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event){
        if(!ENABLED||!(event.getEntity() instanceof ServerPlayer p))return;
        var s=RobotBody.shape(p);var world=p.serverLevel();
        if(s==null||s.boxes().isEmpty()||!p.isAlive()||p.isSpectator()||!p.mayBuild()
            ||world.dimension().equals(RobotWorkshop.LEVEL)){stop(p);return;}
        var run=RUNS.computeIfAbsent(p,ignored->new Run());
        if(run.shape!=s)configure(run,s,p);
        if(run.mounts.isEmpty())return;
        var drive=p.server.getLevel(RobotWorkshop.LEVEL);if(drive==null){stop(p);return;}
        long now=world.getGameTime();
        // Ticket expires on logout/shape change; no persistent force loads.
        if(now%12==0) {
            Set<ChunkPos> chunks=new HashSet<>();
            for(var m:run.mounts)chunks.add(new ChunkPos(RobotAssembly.CELLS[m.index].world(run.origin)));
            for(var c:chunks)drive.getChunkSource().addRegionTicket(DRIVE,c,2,c);
        }
        var motion=p.getDeltaMovement();
        if(p.isPassenger()||p.isSwimming()||p.isFallFlying()||p.isCrouching()
            ||motion.horizontalDistanceSqr()>.0016){
            run.jobs.values().forEach(Progress::clear);run.jobs.clear();return;
        }
        for(var mount:run.mounts){
            int index=mount.index;var at=RobotAssembly.CELLS[index].world(run.origin);
            if(!drive.hasChunkAt(at)||!(drive.getBlockEntity(at) instanceof DrillBlockEntity motor)){
                clear(run,index);continue;
            }
            float rpm=motor.getSpeed();
            if(!Float.isFinite(rpm)||rpm==0||motor.isOverStressed()){clear(run,index);continue;}
            var state=motor.getBlockState();
            if(!(state.getBlock() instanceof DrillBlock)||!state.hasProperty(DrillBlock.FACING)){clear(run,index);continue;}
            var face=state.getValue(DrillBlock.FACING);
            var target=hit(p,mount.bounds,run.bottom,face);
            if(target==null||target.getType()!=HitResult.Type.BLOCK||!world.mayInteract(p,target.getBlockPos())){clear(run,index);continue;}
            var pos=target.getBlockPos();
            var block=world.getBlockState(pos);
            float hardness=block.getDestroySpeed(world,pos);
            if(!motor.canBreak(block,hardness)){clear(run,index);continue;}
            var job=run.jobs.get(index);
            if(job==null||job.level!=world||!job.pos.equals(pos)||job.state!=block){
                clear(run,index);job=new Progress(world,pos,block);run.jobs.put(index,job);
            }
            if(now<job.next)continue;
            float speed=Math.abs(rpm/100f);
            job.stage+=Mth.clamp((int)(speed/Math.max(.0001f,hardness)),1,10-job.stage);
            world.playSound(null,pos,block.getSoundType().getHitSound(),SoundSource.BLOCKS,.25f,1);
            if(job.stage<10){
                world.destroyBlockProgress(job.id,pos,job.stage);
                job.next=now+Math.max(1,(int)(hardness/speed)+1);
                continue;
            }
            // Attribute the break to the real owner and obey spawn and mod claims.
            var eventBreak=new BlockEvent.BreakEvent(world,pos,block,p);
            if(!NeoForge.EVENT_BUS.post(eventBreak).isCanceled()&&world.getBlockState(pos)==block){
                BlockHelper.destroyBlock(world,pos,1,stack->Block.popResource(world,pos,stack));
                if(TRACE)com.mojang.logging.LogUtils.getLogger().info(
                    "ROBOT_DRILL_CONTACT cell={} facing={} rpm={} level={} at={} removed={}",
                    index,face,rpm,world.dimension().location(),pos,world.getBlockState(pos)!=block);
            }
            clear(run,index);
        }
    }

    public static void main(String[] args) {
        for(Direction d:Direction.values()){
            if(worldAxis(d,0).distanceTo(new Vec3(d.getStepX(),d.getStepY(),d.getStepZ()))>1e-6)
                throw new AssertionError("wrong direction "+d);
        }
        if(worldAxis(Direction.SOUTH,90).distanceTo(new Vec3(-1,0,0))>1e-6
            ||worldAxis(Direction.DOWN,180).distanceTo(new Vec3(0,-1,0))>1e-6)
            throw new AssertionError("rotation/contact direction");
        System.out.println("ROBOT_DRILL_AXIS_OK six axes, cardinal yaw and vertical axis");
    }
}

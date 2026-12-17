package dev.realwalkers.mixin;

import com.google.gson.JsonParser;
import dev.realwalkers.WagonRoadApproach;
import dev.realwalkers.transport.WagonMotionPolicy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Source-only, explicit-UUID opt-in for one mounted Godone driver. Uses native wagon physics. */
@Pseudo
@Mixin(targets="net.favouriteless.trotting_wagons.common.entities.base.AbstractWagon", remap=false)
abstract class GodoneNpcWagonMixin {
    @Shadow private int speedLevel;
    @Shadow private double currentSpeed;
    @Shadow @org.spongepowered.asm.mixin.Final public double speed;
    @Shadow private UUID[] horseUuids;
    @Shadow @org.spongepowered.asm.mixin.Final private Mob[] horses;

    @Unique private List<BlockPos> godone$road;
    @Unique private UUID godone$driver;
    @Unique private int godone$node = -1;
    @Unique private boolean godone$tried, godone$paused, godone$complete;
    @Unique private int godone$stationary;
    @Unique private double godone$lastX, godone$lastZ;
    @Unique private boolean godone$ownsNativeThrottle;
    @Unique private double godone$plannedSpeed;
    @Unique private long godone$lastPaceLog;
    @Unique private double godone$traceBeforeX,godone$traceBeforeZ,godone$traceBend;
    @Unique private String godone$traceContext;

    /** This value is used by the native collider and mover for each horse and the wagon itself. */
    @Inject(method="handleAcceleration()V",at=@At("HEAD"),cancellable=true,remap=false,require=1)
    private void godone$nativeDraftAcceleration(CallbackInfo ci){
        if(!godone$ownsNativeThrottle)return;
        currentSpeed=WagonMotionPolicy.step(currentSpeed,godone$plannedSpeed,
            WagonMotionPolicy.TEAM_ACCEL,WagonMotionPolicy.TEAM_BRAKE);
        ci.cancel();
    }

    @Inject(method="moveTick()V",at=@At(value="INVOKE",
        target="Lnet/favouriteless/trotting_wagons/common/entities/base/AbstractWagon;handleSteering()V",
        remap=false),remap=false,require=1)
    private void godone$nativeNpcInput(CallbackInfo ci) {
        godone$ownsNativeThrottle=false;godone$plannedSpeed=0;
        var cart=(Entity)(Object)this;
        if (!(cart.level() instanceof ServerLevel level)
            || !BuiltInRegistries.ENTITY_TYPE.getKey(cart.getType()).toString().equals("trotting_wagons:conestoga_wagon")) return;
        var job=dev.realwalkers.territory.FactionRoadPedestrians.wagonJob(cart);
        boolean legacy=job==null&&Boolean.getBoolean("godone.npcWagon")&&
            cart.getStringUUID().equals(System.getProperty("godone.npcWagon.cart",""));
        if(job==null&&!legacy)return;
        if (cart.getPassengers().isEmpty() || !(cart.getPassengers().getFirst() instanceof Mob driver)
            || driver.getVehicle()!=cart || !driver.isAlive()
            || !BuiltInRegistries.ENTITY_TYPE.getKey(driver.getType()).toString().equals("realwalkers:walker")
            || (job!=null?!driver.getUUID().equals(job.driver()):!driver.getStringUUID().equals(System.getProperty("godone.npcWagon.driver","")))) return;
        speedLevel=0;
        var input=(GodoneWagonNativeInput)(Object)this;
        input.godone$setSteeringImpulse(0f);
        if(horseUuids==null||horseUuids.length!=2||horseUuids[0]==null||horseUuids[1]==null
            ||horseUuids[0].equals(horseUuids[1])||horses.length!=2
            ||!(level.getEntity(horseUuids[0]) instanceof Horse left)||!left.isAlive()||horses[0]!=left||left.distanceToSqr(cart)>64
            ||!(level.getEntity(horseUuids[1]) instanceof Horse right)||!right.isAlive()||horses[1]!=right||right.distanceToSqr(cart)>64){
            currentSpeed=0;return; // Hitch safety: never coast with a missing or uncoupled horse.
        }
        godone$ownsNativeThrottle=true;
        if(Boolean.getBoolean("godone.qa.wagonMotion")){
            godone$traceBeforeX=cart.getX();godone$traceBeforeZ=cart.getZ();
            godone$traceContext="braking";godone$traceBend=Double.POSITIVE_INFINITY;
        }
        input.godone$setReverse(false);
        double cruise=WagonMotionPolicy.horseCruise(speed,left.getAttributeValue(Attributes.MOVEMENT_SPEED),right.getAttributeValue(Attributes.MOVEMENT_SPEED));
        if(driver instanceof dev.realwalkers.Walker npc&&dev.realwalkers.CityGateInspection.yields(npc)){
            var next=dev.realwalkers.CityGateInspection.drivingGoal(npc);
            if(next!=null){
                float heading=(float)Math.toDegrees(Math.atan2(cart.getX()-next.x,next.z-cart.getZ()));
                float delta=Mth.wrapDegrees(heading-cart.getYRot());
                input.godone$setSteeringImpulse(Mth.clamp(-delta/17f,-1f,1f));
                if(Math.abs(delta)<90f)
                    godone$plannedSpeed=WagonMotionPolicy.queueTarget(cruise,delta,Math.hypot(next.x-cart.getX(),next.z-cart.getZ()));
            }
            godone$traceContext="gate_queue";
            return;
        }
        if(job!=null&&godone$road!=job.waypoints()){
            godone$road=job.waypoints();godone$driver=job.driver();godone$complete=false;godone$paused=false;
            godone$node=0;godone$stationary=0;godone$lastX=cart.getX();godone$lastZ=cart.getZ();
            godone$tried=true;
            LogUtils.getLogger().info("Godone NPC wagon native route armed: driver={} nodes={}",godone$driver,godone$road.size());
        }
        if (!godone$tried) {
            godone$tried=true;
            try {
                var path=Path.of(System.getProperty("godone.npcWagon.route","evidence/intercity-travel-approved.json"));
                if(Files.size(path)>1_000_000)throw new IllegalArgumentException("oversized route");
                var spec=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                if(!spec.get("pavement_continuity_verified").getAsBoolean())throw new IllegalArgumentException("unapproved road");
                var line=spec.getAsJsonArray("route");
                if(line.size()<2||line.size()>10_000)throw new IllegalArgumentException("unexpected road length");
                var points=new ArrayList<BlockPos>(line.size());
                for(int i=0;i<line.size();i++){
                    var row=line.get(i).getAsJsonArray();
                    int xx=row.get(1).getAsInt(), zz=row.get(2).getAsInt(), yy=Math.floorDiv(row.get(3).getAsInt(),2)+1;
                    if(row.get(0).getAsInt()!=i||Math.abs((long)xx)>30_000_000L||Math.abs((long)zz)>30_000_000L
                     || yy<level.getMinBuildHeight()||yy>=level.getMaxBuildHeight())throw new IllegalArgumentException("invalid route row "+i);
                    var p=new BlockPos(xx,yy,zz);
                    if(!points.isEmpty() && p.distSqr(points.getLast())>5)throw new IllegalArgumentException("road gap at "+i);
                    points.add(p);
                }
                if(Boolean.getBoolean("godone.npcWagon.return"))java.util.Collections.reverse(points);
                int index=0;
                if(Boolean.getBoolean("godone.npcWagon.resume")){
                    index=Integer.getInteger("godone.npcWagon.startIndex",-1);
                    if(index<0||index>=points.size())throw new IllegalArgumentException("invalid explicitly selected resume index");
                }
                if(godone$distance(cart,points.get(index))>16||Math.abs(cart.getY()-points.get(index).getY())>3)
                    throw new IllegalArgumentException("wagon is not at the approved start index");
                godone$road=List.copyOf(points);
                godone$driver=driver.getUUID(); godone$node=index;
                godone$lastX=cart.getX();godone$lastZ=cart.getZ();
                LogUtils.getLogger().info("Godone NPC wagon route armed at road index {} / {}",index,points.size());
            } catch(Exception e) {
                godone$paused=true;
                LogUtils.getLogger().warn("Godone NPC wagon refused to start",e);
            }
        }
        if(godone$road==null||godone$paused||godone$complete||!driver.getUUID().equals(godone$driver))return;
        int last=godone$road.size()-1;
        double nearest=godone$distance(cart,godone$road.get(godone$node));
        for(int i=godone$node+1, end=Math.min(last,i+8); i<=end; i++){
            double d=godone$distance(cart,godone$road.get(i));
            if(d+0.04<nearest){nearest=d;godone$node=i;}
        }
        if(godone$node>=last-3&&godone$distance(cart,godone$road.getLast())<=3.61){
            godone$complete=true;
            LogUtils.getLogger().info("Godone NPC wagon arrived with driver {} and two live horses",driver.getUUID());return;
        }
        if(nearest>16||Math.abs(cart.getY()-godone$road.get(godone$node).getY())>4){godone$stop("outside approved corridor");return;}
        int ahead=Math.min(last,godone$node+4);
        var target=godone$road.get(ahead);
        for(int i=godone$node;i<=Math.min(last,ahead+4);i++){
            var p=godone$road.get(i);
            if(!level.hasChunk(p.getX()>>4,p.getZ()>>4))return; // never force-load unexplored chunks
        }
        float goal=(float)Math.toDegrees(Math.atan2(cart.getX()-target.getX()-.5,target.getZ()+.5-cart.getZ()));
        float error=Mth.wrapDegrees(goal-cart.getYRot());
        if(Math.abs(error)>108f){godone$stop("start or bend heading misaligned");return;}
        float steer=Mth.clamp(-error/(job!=null?10f:22f),-1f,1f); // wagon subtracts impulse from yaw.
        input.godone$setSteeringImpulse(Math.abs(error)<1.5f?0f:steer);
        var bend=WagonRoadApproach.preview(godone$road,godone$node,cart.position());
        double gate=WagonRoadApproach.gateDistance(cart,target.getX()+.5-cart.getX(),target.getZ()+.5-cart.getZ());
        godone$plannedSpeed=WagonMotionPolicy.teamTarget(cruise,error,bend.angle(),bend.distance(),gate,bend.end());
        godone$traceContext=gate<11?"gate_approach":bend.distance()<8?"curve":"road";godone$traceBend=bend.distance();
        double dx=cart.getX()-godone$lastX,dz=cart.getZ()-godone$lastZ;
        godone$lastX=cart.getX(); godone$lastZ=cart.getZ();
        if(dx*dx+dz*dz<0.0001){if(++godone$stationary>=90)godone$stop("native horse/wagon collision or no motion");}
        else godone$stationary=0;
    }
    @Unique private void godone$stop(String reason){
        speedLevel=0;godone$plannedSpeed=0;currentSpeed=0;((GodoneWagonNativeInput)(Object)this).godone$setSteeringImpulse(0f);godone$paused=true;
        LogUtils.getLogger().warn("Godone NPC wagon stopped at road index {}: {}",godone$node,reason);
    }
    @Inject(method="moveTick()V",at=@At("RETURN"),remap=false,require=1)
    private void godone$tracePhysicalDisplacement(CallbackInfo ci){
        if(!godone$ownsNativeThrottle||!Boolean.getBoolean("godone.qa.wagonMotion"))return;
        var cart=(Entity)(Object)this;
        if(cart.level().getGameTime()<godone$lastPaceLog+5)return;
        godone$lastPaceLog=cart.level().getGameTime();
        double moved=Math.hypot(cart.getX()-godone$traceBeforeX,cart.getZ()-godone$traceBeforeZ);
        LogUtils.getLogger().info("GODONE_WAGON_NATIVE_PACE context={} node={} movedBlocksPerTick={} throttleBlocksPerTick={} goalBlocksPerTick={} bendAhead={}",
            godone$traceContext,godone$node,moved,currentSpeed,godone$plannedSpeed,godone$traceBend);
    }
    @Unique private static double godone$distance(Entity cart,BlockPos p) {
        double x=cart.getX()-p.getX()-.5,z=cart.getZ()-p.getZ()-.5;
        return x*x+z*z;
    }
}

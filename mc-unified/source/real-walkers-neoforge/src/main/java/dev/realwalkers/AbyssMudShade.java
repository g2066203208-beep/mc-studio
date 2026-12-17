package dev.realwalkers;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** A short-lived, actual hostile actor. The hunt state chooses its goal; vanilla block collision governs each move. */
public final class AbyssMudShade extends Monster {
 public static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("realwalkers","abyss_mud_shade");
 private static final EntityDataAccessor<Integer> PHASE=SynchedEntityData.defineId(AbyssMudShade.class,EntityDataSerializers.INT);
 private static final EntityDataAccessor<Boolean> SIGNAL=SynchedEntityData.defineId(AbyssMudShade.class,EntityDataSerializers.BOOLEAN);
 private static EntityType<AbyssMudShade> TYPE;
 public enum Phase { PURSUIT, GRAPPLE, SINK }
 private static final Phase[] PHASES=Phase.values();
 private int clientPhaseAt;

 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class Register {
  @SubscribeEvent public static void types(RegisterEvent e){
   e.register(Registries.ENTITY_TYPE,ID,()->{
    TYPE=EntityType.Builder.of(AbyssMudShade::new,MobCategory.MONSTER).sized(1.12f,1.05f)
      .clientTrackingRange(7).updateInterval(1).noSave().build(ID.toString());
    return TYPE;
   });
  }
  @SubscribeEvent public static void attributes(EntityAttributeCreationEvent e){
   if(TYPE!=null)e.put(TYPE,Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,10)
     .add(Attributes.MOVEMENT_SPEED,.29).add(Attributes.KNOCKBACK_RESISTANCE,.90).build());
  }
 }

 public static AbyssMudShade create(ServerLevel level){return TYPE==null?null:TYPE.create(level);}
 public AbyssMudShade(EntityType<? extends Monster> type,Level level){
  super(type,level);
  setNoGravity(true);setNoAi(true);setSilent(true);
 }
 @Override protected void defineSynchedData(SynchedEntityData.Builder builder){
  super.defineSynchedData(builder);builder.define(PHASE,0);builder.define(SIGNAL,false);
 }
 public Phase phase(){return PHASES[Math.clamp(entityData.get(PHASE),0,PHASES.length-1)];}
 public void phase(Phase phase){if(!level().isClientSide)entityData.set(PHASE,phase.ordinal());}
 public boolean signal(){return entityData.get(SIGNAL);}
 public void signal(boolean value){if(!level().isClientSide)entityData.set(SIGNAL,value);}

 @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
  super.onSyncedDataUpdated(key);if(key==PHASE&&level().isClientSide)clientPhaseAt=tickCount;
 }
 public float phaseBlend(float partial){
  float t=Mth.clamp((tickCount-clientPhaseAt+partial)/8f,0f,1f);return t*t*(3-2*t);
 }

 /**
  * Move toward a single target point, never setting raw coordinates. The caller may wait for approved
  * non-colliding mud blocks; this actor cannot reach the other side of untouched solid terrain.
  */
 public boolean advanceTo(Vec3 point){
  if(level().isClientSide)return false;
  var from=position();var step=point.subtract(from);
  if(step.lengthSqr()>1.18*1.18)step=step.normalize().scale(1.18);
  if(step.horizontalDistanceSqr()>.001){
   float desired=(float)(Mth.atan2(step.z,step.x)*Mth.RAD_TO_DEG)-90;
   setYRot(getYRot()+Mth.clamp(Mth.wrapDegrees(desired-getYRot()),-25f,25f));
   setYHeadRot(getYRot());yBodyRot=getYRot();
  }
  move(MoverType.SELF,step);
  return position().distanceToSqr(from)>.000025;
 }

 @Override public void tick(){
  super.tick();
  if(!level().isClientSide&&tickCount>20*25)discard();
 }
 @Override public boolean isPushable(){return false;}
 @Override public boolean removeWhenFarAway(double distance){return false;}
 @Override public AABB getBoundingBoxForCulling(){return super.getBoundingBoxForCulling().inflate(.95,.45,.95);}
}

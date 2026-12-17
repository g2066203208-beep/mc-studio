package dev.realwalkers;

import dev.leo.sableplayerragdoll.mob.block.entity.MobRagdollPartBlockEntity;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import org.joml.Vector3d;

/** Loaded only with Sable installed. Resolve physical native limb in world space, not an item name or fake tag. */
final class DetectiveSableBridge {
 static UUID bindCorpse(net.minecraft.server.level.ServerLevel l,Walker victim){
  if(dev.leo.sableplayerragdoll.api.RagdollAPI.isMobRagdolled(victim))return dev.leo.sableplayerragdoll.mob.MobRagdollSourceRecovery.session(victim);
  return dev.leo.sableplayerragdoll.api.RagdollAPI.spawnMobless(l,victim.getType(),victim.position(),Vec3.ZERO,12000);
 }
 record Body(UUID source,UUID assembly,BlockPos world){}
 static java.util.Map<UUID,BlockPos> torsos(net.minecraft.server.level.ServerLevel l,java.util.Set<UUID> ids){
  var out=new java.util.HashMap<UUID,BlockPos>();var container=SubLevelContainer.getContainer(l);
  if(container==null)return out;
  for(var e:dev.leo.sableplayerragdoll.mob.MobRagdollAssemblyData.loaded(l).values()){
   if(!ids.contains(e.sessionId()))continue;
   for(var part:e.partInfos().entrySet()){
    if(part.getValue().role()!=dev.leo.sableplayerragdoll.mob.block.MobPartRole.TORSO)continue;
    var limb=e.partIds().get(part.getKey());
    if(limb!=null&&container.getSubLevel(limb) instanceof ServerSubLevel body){
      var pose=body.logicalPose().position();
      out.put(e.sessionId(),BlockPos.containing(pose.x(),pose.y(),pose.z()));break;
    }
   }
  }
  return out;
 }
 static Body bodyAt(ServerPlayer detective,BlockPos local){
  var l=detective.serverLevel();
  if(!(l.getBlockEntity(local) instanceof MobRagdollPartBlockEntity body))return null;
  var identity=body.ragdollIdentity();var source=body.sourceEntityId();
  if(!identity.known()||identity.severed()||identity.owner()==null||identity.limb()==null)return null;
  var containers=SubLevelContainer.getContainer(l);
  if(containers==null||!(containers.getSubLevel(identity.limb()) instanceof ServerSubLevel part))return null;
  var pose=part.logicalPose().transformPosition(new Vector3d(local.getX()+.5,local.getY()+.5,local.getZ()+.5));
  var target=new Vec3(pose.x,pose.y,pose.z);var eye=detective.getEyePosition();
  if(target.distanceToSqr(eye)>22.0||detective.getLookAngle().dot(target.subtract(eye).normalize())<.90)return null;
  var hit=l.clip(new ClipContext(eye,target,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,detective));
  if(hit.getType()!=HitResult.Type.MISS&&hit.getLocation().distanceToSqr(target)>.7*.7)return null;
  return new Body(source,identity.owner(),BlockPos.containing(target));
 }
}

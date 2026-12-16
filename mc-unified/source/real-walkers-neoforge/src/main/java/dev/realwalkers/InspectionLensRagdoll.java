package dev.realwalkers;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import dev.leo.sableplayerragdoll.mob.MobRagdollSourceRecovery;
import dev.leo.sableplayerragdoll.mob.block.entity.MobRagdollPartBlockEntity;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import org.joml.Vector3d;

/** Native Sable source must still be present: never synthesize a backpack from a limb or fabricate a corpse. */
final class InspectionLensRagdoll {
    record Target(Walker source,BooleanSupplier access){}
    private InspectionLensRagdoll(){}
    static Target resolve(ServerPlayer actor,BlockPos at){
        var level=actor.serverLevel();
        if(!(level.getBlockEntity(at) instanceof MobRagdollPartBlockEntity body))return null;
        var identity=body.ragdollIdentity();
        UUID owner=identity.owner(),limb=identity.limb(),source=body.sourceEntityId();
        if(!identity.known()||identity.severed()||owner==null||limb==null||source==null||
            !(level.getEntity(source) instanceof Walker walker))return null;
        BlockPos local=at.immutable();
        BooleanSupplier access=()->{
            if(actor.level()!=level||walker.level()!=level||walker.isRemoved()||
                !MobRagdollSourceRecovery.active(walker)||!MobRagdollSourceRecovery.matches(walker,owner)||
                !(level.getBlockEntity(local) instanceof MobRagdollPartBlockEntity current))return false;
            var id=current.ragdollIdentity();
            if(!source.equals(current.sourceEntityId())||!id.known()||id.severed()||
                !owner.equals(id.owner())||!limb.equals(id.limb()))return false;
            var sublevels=SubLevelContainer.getContainer(level);
            if(sublevels==null||!(sublevels.getSubLevel(limb) instanceof ServerSubLevel part))return false;
            var q=part.logicalPose().transformPosition(new Vector3d(local.getX()+.5,local.getY()+.5,local.getZ()+.5));
            var worldPoint=new Vec3(q.x,q.y,q.z);
            var eye=actor.getEyePosition();
            var hit=level.clip(new ClipContext(eye,worldPoint,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));
            boolean visible=hit.getType()==HitResult.Type.MISS||hit.getLocation().distanceToSqr(worldPoint)<=.66*.66;
            return LensInspectionPolicy.allow(actor.isSpectator(),false,false,false,true,
                eye.distanceToSqr(worldPoint),visible);
        };
        return access.getAsBoolean()?new Target(walker,access):null;
    }
}

package dev.cloudwindow;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.List;

/** Single-rider test fixture only, using vanilla dimension transition. Not a seamless presentation path. */
final class SableOccupiedCrossing {
    record Result(ServerSubLevel destination,double positionError,double velocityError,
                  double linearError,double angularError,double deckSettle) {}
    static Result commit(ServerSubLevel hull,ServerLevel to,ServerPlayer rider,Vec3 offset,ShipPortalSpan.Span span){
        var from=hull.getLevel();
        var old=SubLevelContainer.getContainer(from);
        var next=SubLevelContainer.getContainer(to);
        var id=hull.getUniqueId();
        if(!span.mayHandOff()||!id.equals(span.owner())||old.getSubLevel(id)!=hull
            ||rider.serverLevel()!=from||!rider.isAlive()||rider.isPassenger()||rider.hasDisconnected()
            ||SableNativeDeck.sample(rider,hull).evidence()!=SableNativeDeck.Evidence.FRESH_DECK)
            throw new IllegalStateException("tail or deck-contact precondition not met");
        Vec3 start=rider.position(),finish=start.add(offset),motion=rider.getDeltaMovement();
        float yaw=rider.getYRot(),pitch=rider.getXRot();
        if(!to.hasChunkAt(BlockPos.containing(finish))||!to.getWorldBorder().isWithinBounds(BlockPos.containing(finish))
            ||!to.noCollision(rider,rider.getBoundingBox().move(offset)))
            throw new IllegalStateException("destination rider space unavailable");
        var body=RigidBodyHandle.of(hull);
        var linear=new Vector3d(body.getLinearVelocity());
        var angular=new Vector3d(body.getAngularVelocity());
        var raw=SubLevelSerializer.toData(hull,List.of()).fullTag();
        var draft=SablePlotDraft.prepare(raw,SablePlotLab.snapshot(from),SablePlotLab.snapshot(to),
            next.getSubLevel(id)!=null,offset.x,offset.y,offset.z);
        if(!draft.stillFree(SablePlotLab.snapshot(to),next.getSubLevel(id)!=null))
            throw new IllegalStateException("destination hull slot changed");
        var init=draft.tag();
        init.remove("linear_velocity");init.remove("angular_velocity");
        ServerSubLevel dst=null;
        boolean destinationReady=false;
        try {
            dst=SubLevelSerializer.fullyLoad(to,SubLevelSerializer.fromData(init));
            if(dst==null||next.getSubLevel(id)!=dst)throw new IllegalStateException("destination hull missing");
            var rb=RigidBodyHandle.of(dst);
            rb.addLinearAndAngularVelocity(linear.sub(rb.getLinearVelocity(),new Vector3d()),
                angular.sub(rb.getAngularVelocity(),new Vector3d()));
            double le=rb.getLinearVelocity().distance(linear),ae=rb.getAngularVelocity().distance(angular);
            var expectedHull=hull.logicalPose().position().add(offset.x,offset.y,offset.z,new Vector3d());
            if(le>.001||ae>.001||dst.logicalPose().position().distance(expectedHull)>.001
                ||Math.abs(dst.logicalPose().orientation().dot(hull.logicalPose().orientation()))<.9999)
                throw new IllegalStateException("destination changed ship pose or momentum");
            // Plot registration and a new hull's world-space collision bounds are separate.
            // Prime the native current/previous poses before routing the player.
            dst.updateLastPose();
            dst.updateBoundingBox();
            dst.forceUpdateGlobalBounds();
            var probeBox=new dev.ryanhcode.sable.companion.math.BoundingBox3d(rider.getBoundingBox().move(offset).inflate(.0625));
            boolean indexed=false;
            for(var entity:next.queryIntersecting(probeBox))if(entity==dst){indexed=true;break;}
            if(!indexed)throw new IllegalStateException("native destination collision query did not find the staged hull: "+dst.boundingBox()+" / "+probeBox);
            var moved=rider.changeDimension(new DimensionTransition(to,finish,motion,yaw,pitch,DimensionTransition.DO_NOTHING));
            if(moved!=rider||rider.serverLevel()!=to)throw new IllegalStateException("rider did not arrive");
            // This is the player's own velocity. Sable resumes delivery of deck motion on native contact.
            rider.setDeltaMovement(motion);rider.hurtMarked=true;
            var pos=rider.position().distanceTo(finish);
            var vel=rider.getDeltaMovement().distanceTo(motion);
            if(pos>.001||vel>.001)throw new IllegalStateException("rider position or velocity changed");
            // Let Sable solve one ordinary grounded downward step on the destination
            // before releasing the source plot. No forced tracking ID or stand-on-air flag.
            double mappedY=rider.getY();
            rider.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(0,-.03125,0));
            var landed=SableNativeDeck.sample(rider,dst).evidence()==SableNativeDeck.Evidence.FRESH_DECK;
            double settle=mappedY-rider.getY();
            if(!landed||settle < -1e-6||settle>.03125+1e-6)
                throw new IllegalStateException("destination deck did not take the actual downward collision step, movement="+settle);
            rider.setDeltaMovement(motion);rider.hurtMarked=true;
            destinationReady=true;
            old.removeSubLevel(hull,SubLevelRemovalReason.REMOVED);
            if(old.getSubLevel(id)!=null||next.getSubLevel(id)!=dst)
                throw new IllegalStateException("two hull owners after server handoff");
            return new Result(dst,pos,vel,le,ae,settle);
        }catch(RuntimeException|Error error){
            // Never delete a possible sole copy. If rider was moved but commit is still incomplete,
            // recover source membership before discarding staging; preserve evidence if recovery fails.
            if(!destinationReady&&old.getSubLevel(id)==hull){
                if(rider.serverLevel()==to){
                    try{rider.changeDimension(new DimensionTransition(from,start,motion,yaw,pitch,DimensionTransition.DO_NOTHING));}
                    catch(RuntimeException|Error rollback){error.addSuppressed(rollback);}
                }
                if(rider.serverLevel()==from&&next.getSubLevel(id) instanceof ServerSubLevel staged)
                    next.removeSubLevel(staged,SubLevelRemovalReason.REMOVED);
            }
            throw error;
        }
    }
    private SableOccupiedCrossing(){}
}

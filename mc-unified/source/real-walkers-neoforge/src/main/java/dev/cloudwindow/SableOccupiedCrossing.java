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
        dev.realwalkers.DeckCombatQa.Transfer crew=null;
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
            // Sable 2.0.6's ServerPlayer branch does not solve plate geometry from Entity.move:
            // it consumes the active tracked sublevel. Transfer that one native association only
            // after independently verifying that the mapped solid deck actually supports the feet.
            assertMatchingSupport(hull,dst,start,finish);
            crew=dev.realwalkers.DeckCombatQa.plan(hull,dst,offset);
            crew.commit();
            SableClientHandoffQa.send(rider,dst,to,finish);
            var moved=PortalCommitQa.change(rider,new DimensionTransition(to,finish,motion,yaw,pitch,DimensionTransition.DO_NOTHING));
            if(moved!=rider||rider.serverLevel()!=to)throw new IllegalStateException("rider did not arrive");
            // This is the player's own velocity. Sable resumes delivery of deck motion on native contact.
            rider.setDeltaMovement(motion);rider.hurtMarked=true;
            var pos=rider.position().distanceTo(finish);
            var vel=rider.getDeltaMovement().distanceTo(motion);
            if(pos>.001||vel>.001)throw new IllegalStateException("rider position or velocity changed");
            var movement=(dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension)(Object)rider;
            movement.sable$setTrackingSubLevel(dst);
            if(movement.sable$getTrackingSubLevel()!=dst)
                throw new IllegalStateException("Sable rejected checked deck association");
            double settle=0;
            destinationReady=true;
            // The source removal packet stores only its plot slot, no dimension. The old
            // client world is already discarded for this rider after changeDimension;
            // sending this to the destination may untrack an unrelated hull on that slot.
            // Only drop the migrated rider from this hull's source audience. Everyone
            // still in the source level receives Sable's unchanged native removal.
            boolean removedOldRecipient=hull.getTrackingPlayers().remove(rider.getUUID());
            org.slf4j.LoggerFactory.getLogger("sable_rider_span_qa").info(
                "SABLE_OCCUPIED_PACKET_ORDER departedRecipientRemoved={} remainingSourceObservers={}",
                removedOldRecipient,hull.getTrackingPlayers().size());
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
                boolean crewRecovered=crew==null||crew.rollback();
                if(crewRecovered&&rider.serverLevel()==from&&next.getSubLevel(id) instanceof ServerSubLevel staged)
                    next.removeSubLevel(staged,SubLevelRemovalReason.REMOVED);
            }
            throw error;
        }
    }
    /** Validate the authoritative deck shape without relying on a pre-transition collision cache. */
    static boolean onActualDestinationDeck(ServerPlayer player,ServerSubLevel hull){
        if(player.serverLevel()!=hull.getLevel()||!player.onGround()||player.getDeltaMovement().y>.14||
           dev.ryanhcode.sable.Sable.HELPER.getTrackingSubLevel(player)!=hull)return false;
        var pos=player.position();
        var local=hull.logicalPose().transformPositionInverse(new Vector3d(pos.x,pos.y,pos.z));
        try{supportBlock(hull,local);return true;}catch(IllegalStateException unsupported){return false;}
    }
    private static void assertMatchingSupport(ServerSubLevel from,ServerSubLevel to,Vec3 start,Vec3 finish){
        var src=from.logicalPose().transformPositionInverse(new Vector3d(start.x,start.y,start.z));
        var dst=to.logicalPose().transformPositionInverse(new Vector3d(finish.x,finish.y,finish.z));
        var a=supportBlock(from,src);var b=supportBlock(to,dst);
        if(!a.equals(b))throw new IllegalStateException("deck material changed after relocation");
        org.slf4j.LoggerFactory.getLogger("sable_rider_span_qa").info(
            "SABLE_OCCUPIED_SUPPORT matched={} sourceFootY={} destinationFootY={} nativeTrackerSeededAfterCheck=true",
            a,src.y,dst.y);
    }
    private static net.minecraft.world.level.block.state.BlockState supportBlock(ServerSubLevel craft,Vector3d feet){
        var pose=craft.logicalPose();
        var up=pose.orientation().transform(new Vector3d(0,1,0));
        if(up.y<.55)throw new IllegalStateException("deck is tilted too far to support a standing rider");
        var worldFoot=pose.transformPosition(new Vector3d(feet));
        var end=pose.transformPositionInverse(new Vector3d(worldFoot).sub(0,.90,0));
        var upper=pose.transformPositionInverse(new Vector3d(worldFoot).add(0,.08,0));
        var from=new Vec3(upper.x,upper.y,upper.z);
        var to=new Vec3(end.x,end.y,end.z);
        var level=craft.getLevel();
        var bounds=craft.getPlot().getBoundingBox();
        net.minecraft.world.level.block.state.BlockState match=null;
        double closest=Double.POSITIVE_INFINITY;
        int fx=BlockPos.containing(feet.x,feet.y,feet.z).getX(),fy=BlockPos.containing(feet.x,feet.y,feet.z).getY(),
            fz=BlockPos.containing(feet.x,feet.y,feet.z).getZ();
        for(int x=fx-1;x<=fx+1;x++)for(int y=fy-2;y<=fy+1;y++)for(int z=fz-1;z<=fz+1;z++){
            if(x<bounds.minX()||x>bounds.maxX()||y<bounds.minY()||y>bounds.maxY()||z<bounds.minZ()||z>bounds.maxZ())continue;
            var block=new BlockPos(x,y,z); var state=level.getBlockState(block);
            for(var shape:state.getCollisionShape(level,block).toAabbs()){
                var hit=shape.move(block).clip(from,to).orElse(null);
                if(hit==null)continue;
                double dist=from.distanceToSqr(hit);
                if(dist<closest){closest=dist;match=state;}
            }
        }
        if(match==null)throw new IllegalStateException("no actual deck under mapped world-down ray: "+feet);
        return match;
    }
    private SableOccupiedCrossing(){}
}

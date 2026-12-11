package dev.cloudwindow;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.LivingEntityMovementExtension;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3dc;

/** Native detector used by controlled QA; cached tracking alone is not evidence of contact. */
final class SableNativeDeck {
    enum Evidence { FRESH_DECK, NATIVE_SEAT, STALE_OR_AIRBORNE, UNRELATED }
    record Observation(Evidence evidence,Vec3 ownBlocksPerTick,Vec3 carriedBlocksPerTick) {
        Vec3 diagnosticWorldBlocksPerSecond(){return ownBlocksPerTick.add(carriedBlocksPerTick).scale(20);}
    }
    static Observation sample(ServerPlayer p,ServerSubLevel hull){
        if(!p.isAlive()||p.isSpectator()||p.serverLevel()!=hull.getLevel())
            return new Observation(Evidence.UNRELATED,p.getDeltaMovement(),Vec3.ZERO);
        Vector3dc inherited=((LivingEntityMovementExtension)(Object)p).sable$getInheritedVelocity();
        var carry=new Vec3(inherited.x(),inherited.y(),inherited.z());
        if(p.getVehicle()!=null)
            return new Observation(Sable.HELPER.getVehicleSubLevel(p)==hull?Evidence.NATIVE_SEAT:Evidence.UNRELATED,p.getDeltaMovement(),carry);
        var hit=((EntityMovementExtension)(Object)p).sable$getCollisionInfo();
        if(hit!=null&&hit.trackingSubLevel==hull&&hit.verticalCollisionBelow&&p.onGround())
            return new Observation(Evidence.FRESH_DECK,p.getDeltaMovement(),carry);
        boolean seen=Sable.HELPER.getTrackingSubLevel(p)==hull||Sable.HELPER.getLastTrackingSubLevel(p)==hull;
        return new Observation(seen?Evidence.STALE_OR_AIRBORNE:Evidence.UNRELATED,p.getDeltaMovement(),carry);
    }
    private SableNativeDeck(){}
}

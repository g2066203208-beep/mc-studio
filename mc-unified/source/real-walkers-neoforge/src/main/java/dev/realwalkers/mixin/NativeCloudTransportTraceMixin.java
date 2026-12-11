package dev.realwalkers.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Observe the existing native transfer, limited to disposable, tagged QA specimens. */
@Mixin(targets="dev.cloudwindow.NativeCloud",remap=false)
abstract class NativeCloudTransportTraceMixin {
    @Redirect(method="passLooseEntities",require=1,at=@At(value="INVOKE",
      target="Lnet/minecraft/world/entity/Entity;changeDimension(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;"))
    private static Entity realwalkers$traceLooseTransfer(Entity e,DimensionTransition transition){
        if(!Boolean.getBoolean("nativecloud.entityTransferQa")||!e.getTags().contains("dot_gate_entity_qa"))return e.changeDimension(transition);
        var before=e.getDeltaMovement();
        var from=e.level().dimension().location();
        var uuid=e.getUUID();
        var keys=e.getTags().stream().filter(s->s.startsWith("gateqa_")).sorted().toList();
        var dest=e.changeDimension(transition);
        if(dest!=null){
            var after=dest.getDeltaMovement();
            LoggerFactory.getLogger("native_cloud_entity_qa").info(
               "GATE_ENTITY_TRACE keys={} from={} to={} id={} returnedId={} preVelocity={} postVelocity={} originalRemoved={}",
               keys,from,dest.level().dimension().location(),uuid,dest.getUUID(),before,after,e.isRemoved());
        }
        return dest;
    }
}

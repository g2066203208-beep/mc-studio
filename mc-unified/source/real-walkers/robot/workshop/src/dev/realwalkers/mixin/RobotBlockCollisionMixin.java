package dev.realwalkers.mixin;
import dev.realwalkers.RobotBody;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Entity.class)
abstract class RobotBlockCollisionMixin {
    @Inject(method="isNoGravity",at=@At("HEAD"),cancellable=true,require=0)
    private void realwalkers$noFallWhenEmpty(CallbackInfoReturnable<Boolean> cb){
        if(RobotBody.empty((Entity)(Object)this))cb.setReturnValue(true);
    }
    @Inject(method="collide",at=@At("HEAD"),cancellable=true)
    private void realwalkers$collide(Vec3 p,CallbackInfoReturnable<Vec3> cb){
        Vec3 v=RobotBody.move((Entity)(Object)this,p);if(v!=null)cb.setReturnValue(v);
    }
}

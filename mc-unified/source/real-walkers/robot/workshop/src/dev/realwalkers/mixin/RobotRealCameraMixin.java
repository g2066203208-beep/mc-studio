package dev.realwalkers.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.realwalkers.RobotCameraCapture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
@Pseudo
@Mixin(targets="com.xtracr.realcamera.RealCameraCore",remap=false)
abstract class RobotRealCameraMixin {
    @WrapOperation(method="computeCamera",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),require=0)
    private static void realwalkers$preserveSkinOnlyForProbe(EntityRenderDispatcher src,Entity e,double x,double y,double z,float yaw,float pt,PoseStack p,MultiBufferSource b,int light,Operation<Void> original){
        boolean prior=RobotCameraCapture.PROBE.get();RobotCameraCapture.PROBE.set(true);
        try{original.call(src,e,x,y,z,yaw,pt,p,b,light);}
        finally{RobotCameraCapture.PROBE.set(prior);}
    }
}

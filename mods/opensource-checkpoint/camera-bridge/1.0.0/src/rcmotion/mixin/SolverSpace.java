package rcmotion.mixin;
import rcmotion.Context;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import strm.emfcompat.core.ik.IKFrame;

@Mixin(targets="strm.touchnmotion.ModelSpace",remap=false)
abstract class SolverSpace {
 @WrapOperation(method="frame",at=@At(value="INVOKE",target="Lstrm/emfcompat/core/ik/IKFrame;capture(Lorg/joml/Matrix4f;Lnet/minecraft/world/phys/Vec3;)Lstrm/emfcompat/core/ik/IKFrame;"))
 private static IKFrame rcmotion_frame(Matrix4f nativeModel, Vec3 actualCamera, Operation<IKFrame> original, Entity entity, PoseStack canvas) {
  var draw=Context.DRAW.get();
  if(draw==null || !draw.player().equals(entity.getUUID())) return original.call(nativeModel,actualCamera);
  // World-relative solver copy. Neither the real camera nor the rendered pose stack is edited.
  var offset=draw.origin().subtract(actualCamera);
  var corrected=new Matrix4f().translation((float)offset.x,(float)offset.y,(float)offset.z).mul(draw.unbind()).mul(nativeModel);
  return original.call(corrected,actualCamera);
 }
}

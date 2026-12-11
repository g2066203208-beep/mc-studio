package rcmotion.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import rcmotion.Context;
import strm.emfcompat.core.ik.IKFrame;

@Mixin(
   targets = {"strm.touchnmotion.ModelSpace", "strm.touchnmotion.wallhand.FenceLean", "strm.touchnmotion.blockuse.aeronautics.CockpitControls", "strm.touchnmotion.blockuse.create.TrainCockpit"},
   remap = false
)
abstract class SolverSpace {
   @WrapOperation(
      method = {"frame"},
      at = {@At(
         value = "INVOKE",
         target = "Lstrm/emfcompat/core/ik/IKFrame;capture(Lorg/joml/Matrix4f;Lnet/minecraft/world/phys/Vec3;)Lstrm/emfcompat/core/ik/IKFrame;"
      )},
      require = 0
   )
   private static IKFrame rcmotion_frame(Matrix4f var0, Vec3 var1, Operation<IKFrame> var2, Entity var3, PoseStack var4) {
      return (IKFrame)var2.call(new Object[]{rcmotion_world(var0, var1, var3), var1});
   }

   @WrapOperation(
      method = {"orient"},
      at = {@At(
         value = "INVOKE",
         target = "Lstrm/emfcompat/core/ik/IKFrame;capture(Lorg/joml/Matrix4f;Lnet/minecraft/world/phys/Vec3;)Lstrm/emfcompat/core/ik/IKFrame;"
      )},
      require = 0
   )
   private static IKFrame rcmotion_orient(Matrix4f var0, Vec3 var1, Operation<IKFrame> var2, AbstractClientPlayer var3, PoseStack var4) {
      return (IKFrame)var2.call(new Object[]{rcmotion_world(var0, var1, var3), var1});
   }

   @Unique
   private static Matrix4f rcmotion_world(Matrix4f var0, Vec3 var1, Entity var2) {
      Context.NativeDraw var3 = Context.DRAW.get();
      if (var3 != null && var3.player().equals(var2.getUUID())) {
         Vec3 var4 = var3.origin().subtract(var1);
         return new Matrix4f().translation((float)var4.x, (float)var4.y, (float)var4.z).mul(var3.unbind()).mul(var0);
      } else {
         return var0;
      }
   }
}

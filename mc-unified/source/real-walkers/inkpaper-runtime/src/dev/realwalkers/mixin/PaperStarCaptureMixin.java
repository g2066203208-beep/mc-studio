package dev.realwalkers.mixin;
import com.mojang.blaze3d.vertex.*;
import dev.realwalkers.inkpaper.PaperStars;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
abstract class PaperStarCaptureMixin {
    @Shadow private VertexBuffer starBuffer;
    @Inject(method="drawStars",at=@At("HEAD"),require=1)
    private void realwalkers$begin(Tesselator t,CallbackInfoReturnable<MeshData> cb){PaperStars.begin();}
    @Inject(method="drawStars",at=@At("RETURN"),require=1)
    private void realwalkers$finish(Tesselator t,CallbackInfoReturnable<MeshData> cb){PaperStars.finish();}
    @Redirect(method="drawStars",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/BufferBuilder;addVertex(Lorg/joml/Vector3f;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"),require=4)
    private VertexConsumer realwalkers$capture(BufferBuilder buf,Vector3f position){PaperStars.vertex(position);return buf.addVertex(position);}
    @Redirect(method="renderSky",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V"),require=3)
    private void realwalkers$draw(VertexBuffer b,Matrix4f pose,Matrix4f projection,ShaderInstance shader){
        if(b==starBuffer&&(Object)this==Minecraft.getInstance().levelRenderer)PaperStars.visible(pose,projection);
        b.drawWithShader(pose,projection,shader);
    }
}

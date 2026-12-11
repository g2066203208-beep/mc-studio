package dev.cloudwindow.mixin.sableaperture;
import dev.cloudwindow.SableApertureRenderStaging;

import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.render.dispatcher.VanillaSubLevelRenderDispatcher;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value=VanillaSubLevelRenderDispatcher.class,remap=false)
abstract class SableApertureVanillaMixin {
    @ModifyVariable(method="renderSectionLayer",at=@At("HEAD"),argsOnly=true,ordinal=0,require=1)
    private Iterable<ClientSubLevel> shipPortal$replaceOneOpaque(Iterable<ClientSubLevel> value,Iterable<ClientSubLevel> original,
        RenderType layer,ShaderInstance shader,double x,double y,double z,Matrix4f view,Matrix4f projection,float partial){
        return SableApertureRenderStaging.reserve(value,layer,x,y,z,partial);
    }
}

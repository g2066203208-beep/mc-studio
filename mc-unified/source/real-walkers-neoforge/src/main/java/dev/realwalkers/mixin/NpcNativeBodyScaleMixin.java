package dev.realwalkers.mixin;

import dev.realwalkers.Walker;
import dev.realwalkers.WalkerPlayerView;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The visual player wrapper uses the synchronized scale of its real walking entity. */
@Mixin(value=WalkerPlayerView.class,remap=false)
public abstract class NpcNativeBodyScaleMixin {
    @Inject(method="prepare(Ldev/realwalkers/Walker;)V",at=@At("HEAD"),require=1)
    private void godone$followNativeScale(Walker npc,CallbackInfo ci){
        var view=(WalkerPlayerView)(Object)this;
        var scale=view.getAttribute(Attributes.SCALE);
        if(scale!=null&&Math.abs(scale.getBaseValue()-npc.getScale())>1e-5)scale.setBaseValue(npc.getScale());
    }
}

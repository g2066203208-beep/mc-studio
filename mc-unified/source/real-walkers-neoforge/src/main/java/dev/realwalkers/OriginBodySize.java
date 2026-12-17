package dev.realwalkers;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** One native scale for feet-to-eye dimensions, collision, render and ordinary animation. */
@EventBusSubscriber(modid="realwalkers")
public final class OriginBodySize {
    public static final double CHILD_SCALE=.72;
    private static final ResourceLocation MODIFIER=ResourceLocation.fromNamespaceAndPath("realwalkers","origin_child_scale");
    private OriginBodySize(){}
    static boolean child(LivingEntity e){
        var a=e.getAttribute(Attributes.SCALE);return a!=null&&a.hasModifier(MODIFIER);
    }
    public static void apply(LivingEntity e,boolean small){
        if(e.level().isClientSide)return;
        var scale=e.getAttribute(Attributes.SCALE);if(scale==null||scale.hasModifier(MODIFIER)==small)return;
        if(small)scale.addOrReplacePermanentModifier(new AttributeModifier(MODIFIER,CHILD_SCALE-1,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else scale.removeModifier(MODIFIER);
        e.refreshDimensions();
    }
    private static void player(ServerPlayer p){
        if(p.getServer()==null)return;
        GodoneOriginRuntime.choice(p.getServer()).ifPresent(c->apply(p,c.bodySize()==GodoneOrigin.BodySize.CHILD));
    }
    @SubscribeEvent static void login(PlayerEvent.PlayerLoggedInEvent e){if(e.getEntity() instanceof ServerPlayer p)player(p);}
    @SubscribeEvent static void respawn(PlayerEvent.PlayerRespawnEvent e){if(e.getEntity() instanceof ServerPlayer p)player(p);}
}

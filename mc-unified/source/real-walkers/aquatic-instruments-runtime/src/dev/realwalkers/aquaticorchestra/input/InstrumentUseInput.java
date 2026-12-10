package dev.realwalkers.aquaticorchestra.input;

import dev.realwalkers.aquaticorchestra.AquaticOrchestra;
import dev.realwalkers.aquaticorchestra.InstrumentItem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class InstrumentUseInput {
    private static boolean acceptedDown;

    private InstrumentUseInput() {}

    @SubscribeEvent
    public static void release(ClientTickEvent.Pre event) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.screen!=null || !mc.options.keyUse.isDown()) acceptedDown=false;
    }

    @SubscribeEvent
    public static void suppressRepeatedClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) return;
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.player.isSpectator() || !mc.options.keyUse.isDown()
            || !(mc.player.getItemInHand(event.getHand()).getItem() instanceof InstrumentItem)
            || (mc.hitResult!=null && mc.hitResult.getType()!=HitResult.Type.MISS)) return;
        // Vanilla also invokes use for a held key. In the air, one physical
        // press should start or stop once; block/entity interaction is untouched.
        if (acceptedDown) {
            event.setSwingHand(false);
            event.setCanceled(true);
        } else acceptedDown=true;
    }
}

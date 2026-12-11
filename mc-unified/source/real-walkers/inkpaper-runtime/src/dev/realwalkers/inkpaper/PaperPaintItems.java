package dev.realwalkers.inkpaper;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Separate equipment: there is intentionally no canvas, no automatic painting, and no pigment unlock here. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public final class PaperPaintItems {
    public static final ResourceLocation BRUSH=ResourceLocation.fromNamespaceAndPath("realwalkers","ink_brush");
    public static final ResourceLocation PALETTE=ResourceLocation.fromNamespaceAndPath("realwalkers","pigment_palette");
    @SubscribeEvent public static void register(RegisterEvent e){
        e.register(Registries.ITEM,BRUSH,()->new Item(new Item.Properties().stacksTo(1)));
        e.register(Registries.ITEM,PALETTE,()->new Item(new Item.Properties().stacksTo(1)));
    }
    @SubscribeEvent public static void creative(BuildCreativeModeTabContentsEvent e){
        if(!e.getTabKey().equals(CreativeModeTabs.TOOLS_AND_UTILITIES))return;
        e.accept(BuiltInRegistries.ITEM.get(BRUSH));
        e.accept(BuiltInRegistries.ITEM.get(PALETTE));
    }
    private PaperPaintItems(){}
}

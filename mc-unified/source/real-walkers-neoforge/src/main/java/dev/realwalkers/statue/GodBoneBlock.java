package dev.realwalkers.statue;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = "realwalkers", bus = EventBusSubscriber.Bus.MOD)
public final class GodBoneBlock {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("realwalkers", "god_bone");

    @SubscribeEvent public static void register(RegisterEvent event) {
        event.register(Registries.BLOCK, ID, () -> new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.SNOW).strength(2.5f, 8).sound(SoundType.STONE)));
        event.register(Registries.ITEM, ID, () -> new BlockItem(block(), new Item.Properties()));
    }

    @SubscribeEvent public static void catalog(BuildCreativeModeTabContentsEvent event) {
        if (CreativeModeTabs.BUILDING_BLOCKS.equals(event.getTabKey())) event.accept(BuiltInRegistries.ITEM.get(ID));
    }

    public static Block block() { return BuiltInRegistries.BLOCK.get(ID); }

    private GodBoneBlock() {}
}

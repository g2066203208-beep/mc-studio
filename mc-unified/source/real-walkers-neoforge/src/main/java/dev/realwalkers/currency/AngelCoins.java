package dev.realwalkers.currency;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import java.util.List;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public final class AngelCoins {
    private AngelCoins() {}
    static ResourceLocation id(int tier) {
        return ResourceLocation.fromNamespaceAndPath("realwalkers","angel_coin_"+tier);
    }
    @SubscribeEvent public static void register(RegisterEvent event) {
        event.register(Registries.ITEM,AngelWallet.ID,()->new Item(new Item.Properties().stacksTo(1)));
        for(int i=1;i<=AngelCoinValue.TIERS;i++){
            int tier=i;
            event.register(Registries.ITEM,id(tier),()->new Coin(tier));
        }
    }
    @SubscribeEvent public static void catalog(BuildCreativeModeTabContentsEvent event) {
        if(CreativeModeTabs.INGREDIENTS.equals(event.getTabKey())) {
            event.accept(BuiltInRegistries.ITEM.get(AngelWallet.ID));
            for(int i=1;i<=AngelCoinValue.TIERS;i++)event.accept(BuiltInRegistries.ITEM.get(id(i)));
        }
    }
    static final class Coin extends Item {
        final int tier;
        Coin(int tier){super(new Item.Properties());this.tier=tier;}
        @Override public void appendHoverText(ItemStack stack,TooltipContext ctx,List<Component> tooltip,TooltipFlag flag) {
            tooltip.add(Component.translatableWithFallback("item.realwalkers.angel_coin.value","Value: %s tier-I coins",
                    Long.toString(AngelCoinValue.units(tier))));
        }
    }
}

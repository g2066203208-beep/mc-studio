package dev.realwalkers;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.Item.Properties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Items;

final class RestoredUndeadItems {
   private static final Items REG = DeferredRegister.createItems("realwalkers");
   static final DeferredItem<Item> CAGE = REG.register("recovered_soul_cage", () -> new Item(new Properties().stacksTo(1)));
   static final DeferredItem<SwordItem> SCYTHE = REG.register(
      "recovered_reaper_scythe", () -> new SwordItem(Tiers.DIAMOND, new Properties().attributes(SwordItem.createAttributes(Tiers.DIAMOND, 4, -3.0F)))
   );

   public static void register(IEventBus var0) {
      REG.register(var0);
   }
}

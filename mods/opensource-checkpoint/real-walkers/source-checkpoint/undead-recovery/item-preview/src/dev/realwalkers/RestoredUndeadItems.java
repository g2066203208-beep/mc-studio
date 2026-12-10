package dev.realwalkers;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

final class RestoredUndeadItems {
    private static final DeferredRegister.Items REG=DeferredRegister.createItems("realwalkers");
    static final net.neoforged.neoforge.registries.DeferredItem<Item> CAGE=
        REG.register("recovered_soul_cage",()->new Item(new Item.Properties().stacksTo(1)));
    static final net.neoforged.neoforge.registries.DeferredItem<SwordItem> SCYTHE=
        REG.register("recovered_reaper_scythe",()->new SwordItem(Tiers.DIAMOND,
            new Item.Properties().attributes(SwordItem.createAttributes(Tiers.DIAMOND,4,-3f))));
    public static void register(IEventBus b){REG.register(b);}
}

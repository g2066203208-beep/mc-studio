package dev.realwalkers.aquaticorchestra;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(AquaticOrchestra.ID)
public final class AquaticOrchestra {
    public static final String ID="aquaticorchestra";
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(ID);
    private static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    private static final Map<String,DeferredItem<InstrumentItem>> INSTRUMENTS=new LinkedHashMap<>();
    static {
        ApprovedItems.ALL.forEach(name->INSTRUMENTS.put(name,ITEMS.registerItem(name,InstrumentItem::new,new Item.Properties().stacksTo(1))));
        TABS.register("instruments",()->CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.aquaticorchestra.instruments"))
            .icon(()->new ItemStack(INSTRUMENTS.get("harp").get()))
            .displayItems((params,out)->INSTRUMENTS.values().forEach(instrument->out.accept(instrument.get())))
            .build());
    }

    public AquaticOrchestra(IEventBus bus) {
        ITEMS.register(bus);
        TABS.register(bus);
        bus.addListener(dev.realwalkers.aquaticorchestra.piano.PianoPackets::register);
        bus.addListener(dev.realwalkers.aquaticorchestra.guitar.GuitarPackets::register);
    }
}

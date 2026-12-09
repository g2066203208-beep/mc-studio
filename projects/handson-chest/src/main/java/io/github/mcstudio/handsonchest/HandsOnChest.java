package io.github.mcstudio.handsonchest;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@Mod(value = HandsOnChest.ID, dist = Dist.CLIENT)
public final class HandsOnChest {
    public static final String ID = "handson_chest";
    public HandsOnChest(IEventBus bus) { bus.addListener(this::setup); }
    private void setup(FMLClientSetupEvent event) { event.enqueueWork(ChestStation::register); }
}

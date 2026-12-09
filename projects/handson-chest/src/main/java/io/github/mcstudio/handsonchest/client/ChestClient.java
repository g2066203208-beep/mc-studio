package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.DiegesisClient;
import io.github.mcstudio.handsonchest.ChestStation;
import io.github.mcstudio.handsonchest.HandsOnChest;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@Mod(value=HandsOnChest.ID, dist=Dist.CLIENT)
public final class ChestClient {
    public ChestClient(IEventBus bus) { bus.addListener(this::setup); }
    private void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> DiegesisClient.registerBehavior(ChestStation.ID, view -> new ChestBehavior()));
    }
}

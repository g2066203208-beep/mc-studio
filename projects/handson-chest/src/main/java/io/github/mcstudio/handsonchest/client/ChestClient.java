package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.DiegesisClient;
import io.github.mcstudio.handsonchest.ChestStation;
import io.github.mcstudio.handsonchest.HandsOnChest;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;

@Mod(value=HandsOnChest.ID, dist=Dist.CLIENT)
public final class ChestClient {
    public ChestClient(IEventBus bus) {
        // Explicit standalone registration: do not rely on resource directory discovery
        // or on FMLClientSetupEvent ordering during the first resource reload.
        bus.addListener(ModelEvent.RegisterAdditional.class, event -> {
            event.register(ModelResourceLocation.standalone(model("body")));
            event.register(ModelResourceLocation.standalone(model("lid")));
        });
        DiegesisClient.registerModel(model("body"));
        DiegesisClient.registerModel(model("lid"));
        bus.addListener(this::setup);
    }
    private static ResourceLocation model(String part) {
        return ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID, "diegesis/chest/" + part);
    }
    private void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> DiegesisClient.registerBehavior(ChestStation.ID, view -> new ChestBehavior()));
    }
}

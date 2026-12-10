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
    private static final String[] PARTS={"body","lid","large_body","large_lid","trapped_body","trapped_lid","large_trapped_body","large_trapped_lid"};
    public ChestClient(IEventBus bus) {
        // Explicit standalone registration: do not rely on resource directory discovery
        // or on FMLClientSetupEvent ordering during the first resource reload.
        bus.addListener(ModelEvent.RegisterAdditional.class, event -> {
            for (String part : PARTS) event.register(ModelResourceLocation.standalone(model(part)));
            event.register(ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/jukebox/body")));
            if(net.neoforged.fml.ModList.get().isLoaded("kaleidoscope_tavern"))
                for(String part:new String[]{"body","knob"})event.register(ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/tavern_tap/"+part)));
            event.register(ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/shaker/lid_outline")));
            if(net.neoforged.fml.ModList.get().isLoaded("kaleidoscope_tavern"))event.register(ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/shaker/open_body")));
        });
        for (String part : PARTS) DiegesisClient.registerModel(model(part));
        DiegesisClient.registerModel(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/jukebox/body"));
        if(net.neoforged.fml.ModList.get().isLoaded("kaleidoscope_tavern"))
            for(String part:new String[]{"body","knob"})DiegesisClient.registerModel(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/tavern_tap/"+part));
        DiegesisClient.registerModel(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/shaker/lid_outline"));
        if(net.neoforged.fml.ModList.get().isLoaded("kaleidoscope_tavern"))DiegesisClient.registerModel(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/shaker/open_body"));
        for(String name:new String[]{"handle_outline","support"}){
            if(name.equals("support")&&!net.neoforged.fml.ModList.get().isLoaded("kaleidoscope_cookery"))continue;
            var id=ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/wok/"+name);
            DiegesisClient.registerModel(id);
            bus.addListener(ModelEvent.RegisterAdditional.class,e->e.register(ModelResourceLocation.standalone(id)));
        }
        if(net.neoforged.fml.ModList.get().isLoaded("kaleidoscope_cookery"))for(String name:new String[]{"steamer","stockpot","enamel_basin"}){
            var id=ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/"+name+"/lid");
            DiegesisClient.registerModel(id);
            bus.addListener(ModelEvent.RegisterAdditional.class,e->e.register(ModelResourceLocation.standalone(id)));
        }
        var barrelLid=ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/barrel/lid_outline");
        DiegesisClient.registerModel(barrelLid);
        bus.addListener(ModelEvent.RegisterAdditional.class,e->e.register(ModelResourceLocation.standalone(barrelLid)));
        if(net.neoforged.fml.ModList.get().isLoaded("kaleidoscope_cookery"))for(String name:new String[]{"open_body","lid","handle","water","stream_in","stream_out"}){
            var id=ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/teapot/"+name);
            DiegesisClient.registerModel(id);
            bus.addListener(ModelEvent.RegisterAdditional.class,e->e.register(ModelResourceLocation.standalone(id)));
        }
        if(net.neoforged.fml.ModList.get().isLoaded("kaleidoscope_tavern")){
            var id=ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"diegesis/cocktail/glass");
            DiegesisClient.registerModel(id);
            bus.addListener(ModelEvent.RegisterAdditional.class,e->e.register(ModelResourceLocation.standalone(id)));
        }
        bus.addListener(this::setup);
        if ("compat".equals(System.getenv("CHEST_TEST_SUITE")))
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(HandsOnAudit::tick);
    }
    private static ResourceLocation model(String part) {
        return ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID, "diegesis/chest/" + part);
    }
    private void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (ResourceLocation id : new ResourceLocation[]{ChestStation.ID,ChestStation.LARGE_ID,ChestStation.TRAPPED_ID,ChestStation.LARGE_TRAPPED_ID})
                DiegesisClient.registerBehavior(id,view -> new ChestBehavior());
            DiegesisClient.registerBehavior(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_board"),view -> new CookeryBoardBehavior());
            DiegesisClient.registerBehavior(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_wok"),view -> new CookeryWokBehavior());
            DiegesisClient.registerBehavior(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"jukebox"),view -> new JukeboxBehavior());
            for(String name:new String[]{"steamer","stockpot","teapot","millstone","enamel_basin","oil_pot","stove"})
                DiegesisClient.registerBehavior(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_"+name),view -> new CookeryApplianceBehavior());
            for(String name:new String[]{"kitchenware_racks","kitchen_shelf","shawarma_spit","trash_can"})
                DiegesisClient.registerBehavior(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_"+name),view -> new UtilityStationBehavior());
            DiegesisClient.registerBehavior(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_teacup"),view -> new ServingBehavior());
            for(String name:new String[]{"glassware_holder","tilted_rack","circular_rack","holder","bar_cabinet","cocktail_glass"})
                DiegesisClient.registerBehavior(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"tavern_"+name),view -> new ServingBehavior());
            for(String name:new String[]{"pressing_tub","barrel","shaker"})
                DiegesisClient.registerBehavior(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"tavern_"+name),view -> new CookeryApplianceBehavior());
            DiegesisClient.registerBehavior(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"tavern_tap"),view -> new TavernTapBehavior());
        });
    }
}

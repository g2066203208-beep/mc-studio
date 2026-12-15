package dev.aeroprobe;

import dev.realwalkers.city.FlatRoadPedestrian;
import net.minecraft.client.model.PlayerModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Actual player UVs with hat, jacket, sleeves and trousers intact. */
final class RoadNpcRenderer extends MobRenderer<FlatRoadPedestrian,PlayerModel<FlatRoadPedestrian>> {
    private static final ResourceLocation[] SKINS={
        ResourceLocation.withDefaultNamespace("textures/entity/player/wide/kai.png"),
        ResourceLocation.withDefaultNamespace("textures/entity/player/wide/noor.png"),
        ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png"),
        ResourceLocation.withDefaultNamespace("textures/entity/player/wide/zuri.png")};
    RoadNpcRenderer(EntityRendererProvider.Context c){
        super(c,new PlayerModel<>(RoadNpcFreshPack.bake(c),false),.48f);
        model.setAllVisible(true);
        addLayer(new RoadNpcBodyLayer(this));
        addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
            new net.minecraft.client.model.HumanoidModel<>(c.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER_INNER_ARMOR)),
            new net.minecraft.client.model.HumanoidModel<>(c.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER_OUTER_ARMOR)),
            c.getModelManager()));
        var curios=RoadNpcPlayerModCompat.curios(this);
        if(curios!=null){
            addLayer(curios);
            if(Boolean.getBoolean("godone.npcAppearanceProof"))System.out.println("GODONE_NPC_CURIOS_RENDER_LAYER attached=true");
        }
    }
    @Override public void render(FlatRoadPedestrian npc,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        try(var authored=RoadNpcFreshPack.begin(npc,model)){
            super.render(npc,yaw,partial,pose,buffers,light);
        }
    }
    public static void register(IEventBus bus){bus.addListener(RoadNpcRenderer::install);}
    private static void install(EntityRenderersEvent.RegisterRenderers e){e.registerEntityRenderer(FlatRoadPedestrian.TYPE.get(),RoadNpcRenderer::new);}
    private int reported;
    @Override public ResourceLocation getTextureLocation(FlatRoadPedestrian p){
        int i=Math.floorMod(p.skinIndex(),SKINS.length);
        if((reported&(1<<i))==0&&System.getProperty("godone.flatRoadPedestrians.proof")!=null){
            reported|=1<<i;
            System.out.println("GODONE_ROAD_NPC_MODEL id="+i+" head="+model.head.getClass().getName()+" skin="+SKINS[i]);
        }
        return SKINS[i];
    }
}

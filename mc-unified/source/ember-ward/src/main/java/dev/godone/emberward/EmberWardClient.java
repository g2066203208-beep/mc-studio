package dev.godone.emberward;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid=EmberWard.ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class EmberWardClient {
    private static final Map<EquipmentSlot,String> KEYS = Map.of(EquipmentSlot.HEAD,"helm",
        EquipmentSlot.CHEST,"cuirass",EquipmentSlot.LEGS,"fauld",EquipmentSlot.FEET,"sabatons");
    private static final EnumMap<EquipmentSlot,HumanoidModel<LivingEntity>> MODELS = new EnumMap<>(EquipmentSlot.class);

    private static ModelLayerLocation layer(EquipmentSlot slot) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(EmberWard.ID,KEYS.get(slot)),"main");
    }
    @SubscribeEvent public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        KEYS.forEach((slot,key) -> event.registerLayerDefinition(layer(slot), () -> WardGeometry.make(key)));
    }
    @SubscribeEvent public static void refreshLayers(EntityRenderersEvent.AddLayers event) {
        MODELS.clear(); // Minecraft can rebuild all models after a resource-pack reload.
    }
    @SubscribeEvent public static void registerModels(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> base) {
                if (!KEYS.containsKey(slot)) return base;
                var model=MODELS.computeIfAbsent(slot, key -> new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(layer(key))));
                model.setAllVisible(true);
                return model;
            }
        },EmberWard.HELM,EmberWard.CUIRASS,EmberWard.FAULD,EmberWard.SABATONS);
    }
}

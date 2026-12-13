package dev.realwalkers.statue;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = "realwalkers", bus = EventBusSubscriber.Bus.MOD)
public final class ProxyStatueTypes {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("realwalkers", "divine_proxy_statue");

    @SubscribeEvent public static void register(RegisterEvent event) {
        event.register(Registries.ENTITY_TYPE, ID, () -> EntityType.Builder
            .of(ProxyStatueEntity::new, MobCategory.MISC).sized(16, 32)
            .clientTrackingRange(12).updateInterval(100).fireImmune().build(ID.toString()));
    }

    @SuppressWarnings("unchecked")
    public static EntityType<ProxyStatueEntity> type() {
        return (EntityType<ProxyStatueEntity>) BuiltInRegistries.ENTITY_TYPE.get(ID);
    }

    private ProxyStatueTypes() {}
}

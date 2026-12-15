package dev.realwalkers.cart;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid="aeroprobe",bus=EventBusSubscriber.Bus.MOD)
public final class HandcartRegistry {
    public static final ResourceLocation ID=ResourceLocation.parse("aeroprobe:godone_handcart");
    static final boolean ENABLED=Boolean.getBoolean("godone.handcartPrototype");
    private HandcartRegistry(){}
    @SubscribeEvent public static void register(RegisterEvent e){
        if(!ENABLED)return;
        e.register(Registries.ENTITY_TYPE,ID,()-> EntityType.Builder.<GodoneHandcart>of(GodoneHandcart::new,MobCategory.MISC)
            .sized((float)HandcartGeometry.BODY_WIDTH,(float)HandcartGeometry.BODY_HEIGHT).clientTrackingRange(8).updateInterval(2).build(ID.toString()));
    }
    public static EntityType<?> type(){return BuiltInRegistries.ENTITY_TYPE.getOptional(ID).orElseThrow();}
}

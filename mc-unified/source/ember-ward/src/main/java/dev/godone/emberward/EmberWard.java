package dev.godone.emberward;

import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(EmberWard.ID)
public final class EmberWard {
    public static final String ID = "emberward";
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, ID);
    public static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, ID);
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> MATERIAL = MATERIALS.register("ember_ward", () ->
        new ArmorMaterial(Map.of(ArmorItem.Type.HELMET,2, ArmorItem.Type.CHESTPLATE,6,
            ArmorItem.Type.LEGGINGS,5, ArmorItem.Type.BOOTS,2, ArmorItem.Type.BODY,5),
            9, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.of(Items.IRON_INGOT),
            List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(ID,"ember_ward"))),0F,0F));
    public static final DeferredHolder<Item, ArmorItem> HELM = make("helm",ArmorItem.Type.HELMET);
    public static final DeferredHolder<Item, ArmorItem> CUIRASS = make("cuirass",ArmorItem.Type.CHESTPLATE);
    public static final DeferredHolder<Item, ArmorItem> FAULD = make("fauld",ArmorItem.Type.LEGGINGS);
    public static final DeferredHolder<Item, ArmorItem> SABATONS = make("sabatons",ArmorItem.Type.BOOTS);

    public EmberWard(IEventBus bus) {
        MATERIALS.register(bus);
        ITEMS.register(bus);
        bus.addListener(EmberWard::creative);
    }
    private static DeferredHolder<Item, ArmorItem> make(String name, ArmorItem.Type type) {
        return ITEMS.register(name, () -> new ArmorItem(MATERIAL,type,new Item.Properties().durability(type.getDurability(15))));
    }
    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.COMBAT)) {
            event.accept(HELM.get()); event.accept(CUIRASS.get()); event.accept(FAULD.get()); event.accept(SABATONS.get());
        }
    }
}

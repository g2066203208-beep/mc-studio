package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Issues a uniform once to an explicit guard role; never dresses incidental road traffic. */
final class NpcUniforms {
    private static final String ISSUED = "GodoneIssuedUniform";
    private static final String EPIC = "magistuarmory";
    private static final EquipmentSlot[] SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final List<String> WATCH = List.of("chainmail_helmet", "chainmail_chestplate", "chainmail_leggings", "chainmail_boots");
    private static final List<String> PLATE = List.of("armet", "knight_chestplate", "knight_leggings", "knight_boots");
    private static final Item[] VANILLA_WATCH = {Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS};
    private static final Item[] VANILLA_PLATE = {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};

    private NpcUniforms() {}

    static void forGate(Walker guard, String faction) {
        if("realm_001".equals(faction)){WhiteTowerArmor.equipEmptyGateGuard(guard);if(guard.getMainHandItem().isEmpty())equip(guard,EquipmentSlot.MAINHAND,Items.IRON_SWORD);if(guard.getOffhandItem().isEmpty())equip(guard,EquipmentSlot.OFFHAND,Items.SHIELD);return;}
        boolean plate = "mechanical".equals(faction);
        give(guard, plate ? "mechanical_gate" : "town_gate", plate ? PLATE : WATCH,
            plate ? VANILLA_PLATE : VANILLA_WATCH, true, true);
    }

    static void forEscort(Walker escort) {
        give(escort, "road_escort", WATCH, VANILLA_WATCH, false, false);
    }

    private static void give(Walker npc, String role, List<String> ids, Item[] fallback, boolean full, boolean shield) {
        var n = npc.getPersistentData();
        if (n.contains(ISSUED)) return;
        // A manually dressed NPC keeps the whole existing outfit, not just individual slots.
        for (EquipmentSlot slot : SLOTS) if (!npc.getItemBySlot(slot).isEmpty()) return;
        var armor = resolveArmor(ids);
        boolean nativeSet = armor != null;
        if (!nativeSet) armor = fallback;
        for (int i = 0; i < SLOTS.length; i++) {
            if (full || i == 1 || i == 3) equip(npc, SLOTS[i], armor[i]);
        }
        if (npc.getMainHandItem().isEmpty()) {
            equip(npc, EquipmentSlot.MAINHAND, find("steel_shortsword", Items.IRON_SWORD));
        }
        if (shield && npc.getOffhandItem().isEmpty()) equip(npc, EquipmentSlot.OFFHAND, Items.SHIELD);
        n.putString(ISSUED, role);
        LogUtils.getLogger().info("GODONE_NPC_UNIFORM role={} npc={} native={} chest={} boots={} main={}",
            role, npc.getUUID(), nativeSet, BuiltInRegistries.ITEM.getKey(npc.getItemBySlot(EquipmentSlot.CHEST).getItem()),
            BuiltInRegistries.ITEM.getKey(npc.getItemBySlot(EquipmentSlot.FEET).getItem()),
            BuiltInRegistries.ITEM.getKey(npc.getMainHandItem().getItem()));
    }

    private static Item[] resolveArmor(List<String> ids) {
        Item[] armor = new Item[SLOTS.length];
        for (int i = 0; i < SLOTS.length; i++) {
            var item = find(ids.get(i), Items.AIR);
            if (!(item instanceof ArmorItem piece) || piece.getEquipmentSlot() != SLOTS[i]) return null;
            armor[i] = item;
        }
        return armor;
    }

    private static Item find(String path, Item fallback) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(EPIC, path)).orElse(fallback);
    }

    private static void equip(Walker npc, EquipmentSlot slot, Item item) {
        npc.setItemSlot(slot, new ItemStack(item));
        npc.setDropChance(slot, 0);
    }
}

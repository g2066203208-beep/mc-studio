package dev.realwalkers;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredItem;

public final class WhiteTowerArmor {
    static final String[] IDS={"patrol","archer","lancer","shield","scout","banner"};
    private static final String[] NAMES={"城巡兵","长弓兵","长矛兵","盾卫","斥候","护旗兵"};
    static final String[] SLOTS={"helmet","chestplate","leggings","boots"};
    private static final String[] PIECES={"头盔","胸甲","护腿","靴"};
    private static final ArmorItem.Type[] TYPES={ArmorItem.Type.HELMET,ArmorItem.Type.CHESTPLATE,ArmorItem.Type.LEGGINGS,ArmorItem.Type.BOOTS};
    private static final DeferredRegister<ArmorMaterial> MATERIALS=DeferredRegister.create(Registries.ARMOR_MATERIAL,"realwalkers");
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems("realwalkers");
    private static final Holder<ArmorMaterial> MATERIAL=MATERIALS.register("white_tower",()->{
        var m=ArmorMaterials.IRON.value();
        return new ArmorMaterial(m.defense(),m.enchantmentValue(),m.equipSound(),m.repairIngredient(),List.of(),m.toughness(),m.knockbackResistance());
    });
    private static final DeferredItem<?>[][] PIECE=new DeferredItem[IDS.length][TYPES.length];
    static{
        for(int a=0;a<IDS.length;a++)for(int b=0;b<TYPES.length;b++){
            final int variant=a,slot=b;
            PIECE[a][b]=ITEMS.register(id(a,b),()->new Piece(variant,slot));
        }
    }
    private WhiteTowerArmor(){}
    static String id(int variant,int slot){return "white_tower_"+IDS[variant]+"_"+SLOTS[slot];}
    static void register(IEventBus bus){MATERIALS.register(bus);ITEMS.register(bus);}
    private static final class Piece extends ArmorItem{
        final int variant;
        final int slot;
        Piece(int variant,int slot){
            super(MATERIAL,TYPES[slot],new Item.Properties().durability(TYPES[slot].getDurability(15)));
            this.variant=variant;this.slot=slot;
        }
        @Override public Component getName(ItemStack stack){return Component.literal("众志成城 · "+NAMES[variant]+PIECES[slot]);}
    }
    static int variant(ItemStack item){return item.getItem() instanceof Piece p?p.variant:-1;}
    static ItemStack gear(int set,int slot){return new ItemStack(PIECE[set][slot].get());}
    static final int SHIELD_GUARD=3;
    static void equipEmptyGateGuard(Walker guard){
        var slots=new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
        for(var slot:slots)if(!guard.getItemBySlot(slot).isEmpty())return;
        for(int i=0;i<slots.length;i++){guard.setItemSlot(slots[i],gear(SHIELD_GUARD,i));guard.setDropChance(slots[i],0);}
    }
    /** Only change the old, complete office-issued set; never replace a mixed or customized outfit. */
    static void upgradeLegacyShieldPost(Walker guard){
        var bag=((dev.realwalkers.work.WorkerInventory)(Object)guard).realwalkersWorkInventory();
        var slots=new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
        int previous=variant(guard.getItemBySlot(slots[0]));
        if(previous<0||previous==SHIELD_GUARD)return;
        for(var slot:slots){
            var item=guard.getItemBySlot(slot);
            if(variant(item)!=previous||item.getDamageValue()!=0||item.isEnchanted()||
                item.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME))return;
        }
        int free=0;
        for(int i=0;i<bag.getContainerSize();i++)if(bag.getItem(i).isEmpty())free++;
        if(free<slots.length)return;
        for(int i=0;i<slots.length;i++){
            bag.addItem(guard.getItemBySlot(slots[i]).copy());
            guard.setItemSlot(slots[i],gear(SHIELD_GUARD,i));
            guard.setDropChance(slots[i],0);
        }
        com.mojang.logging.LogUtils.getLogger().info("GODONE_SHIELD_GUARD_UPGRADE npc={} previous={}",guard.getUUID(),IDS[previous]);
    }
}

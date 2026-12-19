package dev.realwalkers;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** Innate physiology only. Does not grant faith skills, spells, weapons, or a divine permit. */
public final class LineageTraits {
    private static final ResourceLocation PHYSIOLOGY=ResourceLocation.fromNamespaceAndPath("realwalkers","lineage_physiology");
    private LineageTraits(){}
    public static boolean independentOfFood(Player player){
        return independentOfFood(CharacterLineageAccess.read(player));
    }
    static boolean independentOfFood(CharacterLineage race){
        return race==CharacterLineage.FAIRY||race==CharacterLineage.MECHANICAL;
    }
    static void apply(LivingEntity actor,CharacterLineage race){
        if(actor.level().isClientSide)return;
        // Low gravity changes the actual arc: it is not unrestricted creative flight.
        mul(actor,Attributes.GRAVITY,race==CharacterLineage.FAIRY?-.60:race==CharacterLineage.MOTHFOLK?-.28:0);
        mul(actor,Attributes.JUMP_STRENGTH,switch(race){case FAIRY->-.27;case RABBITFOLK,FROGFOLK->.20;default->0;});
        mul(actor,Attributes.MOVEMENT_SPEED,race==CharacterLineage.DEERFOLK?.09:0);
        add(actor,Attributes.STEP_HEIGHT,race==CharacterLineage.GOATFOLK?.40:0);
        add(actor,Attributes.WATER_MOVEMENT_EFFICIENCY,race==CharacterLineage.OTTERFOLK?.50:race==CharacterLineage.FROGFOLK?.33:0);
        add(actor,Attributes.OXYGEN_BONUS,race==CharacterLineage.OTTERFOLK||race==CharacterLineage.FROGFOLK?1:0);
        add(actor,Attributes.KNOCKBACK_RESISTANCE,race==CharacterLineage.STONEFOLK?.22:race==CharacterLineage.BEARFOLK?.12:0);
    }
    private static void add(LivingEntity a,Holder<Attribute> type,double amount){
        change(a,type,amount,AttributeModifier.Operation.ADD_VALUE);
    }
    private static void mul(LivingEntity a,Holder<Attribute> type,double amount){
        change(a,type,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
    private static void change(LivingEntity actor,Holder<Attribute> type,double amount,AttributeModifier.Operation op){
        var inst=actor.getAttribute(type);
        if(inst==null)return;
        var old=inst.getModifier(PHYSIOLOGY);
        if(amount==0&&old==null||old!=null&&old.amount()==amount&&old.operation()==op)return;
        inst.removeModifier(PHYSIOLOGY);
        if(amount!=0)inst.addOrUpdateTransientModifier(new AttributeModifier(PHYSIOLOGY,amount,op));
    }
}

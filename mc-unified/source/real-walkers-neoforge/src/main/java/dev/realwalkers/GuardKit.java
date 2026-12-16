package dev.realwalkers;

import java.util.Optional;
import java.util.UUID;
import dev.realwalkers.work.WorkerInventory;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid="realwalkers")
final class GuardKit {
    private static final String OWNER="GodoneGuardKitOriginalOwner";
    private static final String LABEL="GodoneGuardKitOwnerName";
    private static final String ISSUED="GodoneCityGuardKitRegistered";
    private GuardKit(){}
    private static SimpleContainer bag(Walker w){return ((WorkerInventory)(Object)w).realwalkersWorkInventory();}
    static void issue(Walker w){
        var data=w.getPersistentData();
        if(data.getBoolean(ISSUED))return;
        var bag=bag(w);
        int ropePocket=-1;
        for(int i=0;i<bag.getContainerSize();i++)if(bag.getItem(i).isEmpty()){ropePocket=i;break;}
        if(ropePocket<0)return;
        var rope=new ItemStack(dev.realwalkers.encounter.GodoneRestraints.ITEM.get());
        stamp(rope,w);bag.setItem(ropePocket,rope);
        for(EquipmentSlot slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,
                                                  EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND}){
            var item=w.getItemBySlot(slot);
            if(WhiteTowerArmor.variant(item)>=0||item.is(Items.IRON_SWORD)||item.is(Items.SHIELD))stamp(item,w);
        }
        data.putBoolean(ISSUED,true);
    }
    private static void stamp(ItemStack item,Walker owner){
        if(item.isEmpty()||originalOwner(item).isPresent())return;
        CustomData.update(DataComponents.CUSTOM_DATA,item,n->{
            n.putUUID(OWNER,owner.getUUID());n.putString(LABEL,owner.getDisplayName().getString());
        });
    }
    static Optional<UUID> originalOwner(ItemStack item){
        var n=item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return n.hasUUID(OWNER)?Optional.of(n.getUUID(OWNER)):Optional.empty();
    }
    @SubscribeEvent public static void tooltip(ItemTooltipEvent e){
        var item=e.getItemStack();
        originalOwner(item).ifPresent(id->{
            var n=item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            e.getToolTip().add(Component.literal("登记主人："+n.getString(LABEL)+" · "+id.toString().substring(0,8)).withColor(0x977e61));
        });
    }
}

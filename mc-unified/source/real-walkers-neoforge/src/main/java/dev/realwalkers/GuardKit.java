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
    private static final String SWAP="GodoneGuardLensPocket";
    private GuardKit(){}
    private static SimpleContainer bag(Walker w){return ((WorkerInventory)(Object)w).realwalkersWorkInventory();}
    static void issue(Walker w){
        var data=w.getPersistentData();
        if(data.getBoolean(ISSUED))return;
        var bag=bag(w);
        int pocket=-1, ropePocket=-1;
        for(int i=0;i<bag.getContainerSize();i++)if(bag.getItem(i).isEmpty()){
            if(pocket<0)pocket=i;else{ropePocket=i;break;}
        }
        if(ropePocket<0)return;
        ItemStack lens=InspectionLens.issuedTo(w.getUUID());stamp(lens,w);
        bag.setItem(pocket,lens);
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
    static boolean bringLens(Walker guard){
        if(InspectionLens.heldBy(guard))return true;
        var data=guard.getPersistentData();if(data.contains(SWAP))return false;
        var bag=bag(guard);
        for(int i=0;i<bag.getContainerSize();i++){
            var lens=bag.getItem(i);
            if(!InspectionLens.isLens(lens))continue;
            var hand=guard.getMainHandItem();
            guard.setItemSlot(EquipmentSlot.MAINHAND,lens);
            bag.setItem(i,hand);
            data.putInt(SWAP,i);
            return true;
        }
        return false;
    }
    static void stowLens(Walker guard){
        var data=guard.getPersistentData();if(!data.contains(SWAP))return;
        int i=data.getInt(SWAP);data.remove(SWAP);
        var bag=bag(guard);
        if(i<0||i>=bag.getContainerSize())return;
        var hand=guard.getMainHandItem();
        if(!InspectionLens.isLens(hand)){
            // Someone really took the lens. Do not respawn it; return only the weapon still in the original pocket.
            if(hand.isEmpty()&&bag.getItem(i).is(Items.IRON_SWORD)){
                var old=bag.getItem(i);bag.setItem(i,ItemStack.EMPTY);guard.setItemSlot(EquipmentSlot.MAINHAND,old);
            }
            return;
        }
        var old=bag.getItem(i);
        if(!old.isEmpty()&&!old.is(Items.IRON_SWORD))return;
        guard.setItemSlot(EquipmentSlot.MAINHAND,old);
        bag.setItem(i,hand);
    }
    @SubscribeEvent public static void tooltip(ItemTooltipEvent e){
        var item=e.getItemStack();
        originalOwner(item).ifPresent(id->{
            var n=item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            e.getToolTip().add(Component.literal("登记主人："+n.getString(LABEL)+" · "+id.toString().substring(0,8)).withColor(0x977e61));
        });
    }
}

package dev.realwalkers;

import dev.realwalkers.work.WorkerInventory;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Standing inspection is read-only. Authentic downed bodies expose a separate server-authorized transfer. */
public final class InspectionLens {
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(Walkers.ID);
    public static final Supplier<Item> ITEM=ITEMS.register("inspection_lens",()->new Item(new Item.Properties().stacksTo(1)));
    private static final String OWNER="realwalkers_inspection_lens_original_owner";
    private InspectionLens(){}
    static void register(IEventBus bus){
        ITEMS.register(bus);
        bus.addListener(InspectionLens::creativeItems);
        NeoForge.EVENT_BUS.addListener(InspectionLens::entityHit);
        NeoForge.EVENT_BUS.addListener(InspectionLens::entityHitFallback);
        NeoForge.EVENT_BUS.addListener(InspectionLens::bodyHit);
    }
    private static void creativeItems(BuildCreativeModeTabContentsEvent event){
        if(event.getTabKey()==CreativeModeTabs.TOOLS_AND_UTILITIES)event.accept(ITEM.get());
    }
    public static boolean isLens(ItemStack stack){return stack.is(ITEM.get());}
    public static boolean heldBy(LivingEntity actor){
        return isLens(actor.getMainHandItem())||isLens(actor.getOffhandItem());
    }
    /** For guard initial equipment creation only; normal moves/drops/trades retain this component. */
    public static ItemStack issuedTo(UUID originalOwner){
        java.util.Objects.requireNonNull(originalOwner,"original owner");
        var result=new ItemStack(ITEM.get());
        CustomData.update(DataComponents.CUSTOM_DATA,result,tag->tag.putUUID(OWNER,originalOwner));
        return result;
    }
    public static Optional<UUID> owner(ItemStack lens){
        if(!isLens(lens))return Optional.empty();
        var data=lens.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return data.hasUUID(OWNER)?Optional.of(data.getUUID(OWNER)):Optional.empty();
    }
    private static void entityHit(PlayerInteractEvent.EntityInteractSpecific event){
        if(!(event.getEntity() instanceof ServerPlayer actor)||!(event.getTarget() instanceof Walker target))return;
        if(!ordinaryAccess(actor,target))return;
        if(open(actor,target,()->ordinaryAccess(actor,target),false)){
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }
    private static void entityHitFallback(PlayerInteractEvent.EntityInteract event){
        if(event.getEntity() instanceof ServerPlayer actor&&event.getTarget() instanceof Walker target&&
            ordinaryAccess(actor,target)&&open(actor,target,()->ordinaryAccess(actor,target),false)){
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }
    private static boolean ordinaryAccess(ServerPlayer actor,Walker target){
        return !target.isRemoved()&&actor.level()==target.level()&&
            LensInspectionPolicy.allow(actor.isSpectator(),actor.isCreative(),heldBy(actor),
                target.isDeadOrDying(),false,
                actor.getEyePosition().distanceToSqr(target.getBoundingBox().getCenter()),actor.hasLineOfSight(target));
    }
    private static void bodyHit(PlayerInteractEvent.RightClickBlock event){
        if(!(event.getEntity() instanceof ServerPlayer actor)||actor.isSpectator()||
            !ModList.get().isLoaded("sable")||!ModList.get().isLoaded("sable_player_ragdoll"))return;
        try{
            var target=InspectionLensRagdoll.resolve(actor,event.getPos());
            if(target!=null&&open(actor,target.source(),target.access(),true)){
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }catch(LinkageError incompatible){
            // Optional native version was not installed/compatible; never fall back to trusting entity tags.
        }
    }
    private static boolean open(ServerPlayer actor,Walker target,BooleanSupplier access,boolean nativeBody){
        if(!access.getAsBoolean()||!((Object)target instanceof WorkerInventory worker))return false;
        var backing=worker.realwalkersWorkInventory();
        if(backing.getContainerSize()!=36)return false; // never silently relabel arbitrary inventories.
        BooleanSupplier extract=()->LensInspectionPolicy.canTake(actor.isSpectator(),actor.isCreative(),
            target.isDeadOrDying(),nativeBody,access.getAsBoolean());
        boolean loot=extract.getAsBoolean();
        if(actor.containerMenu instanceof Inspection viewing&&viewing.target==target&&viewing.loot==loot&&viewing.stillValid(actor))
            return true;
        actor.openMenu(new SimpleMenuProvider((id,inventory,viewer)->new Inspection(id,inventory,target,backing,access,extract,loot),
            Component.translatable(loot?"container.realwalkers.inspection_loot":"container.realwalkers.inspection_lens",target.getDisplayName())));
        return true;
    }

    static final class Inspection extends ChestMenu {
        private static final EquipmentSlot[] GEAR={
            EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND,EquipmentSlot.BODY
        };
        private final Walker target;
        private final BooleanSupplier access,extract;
        private final SimpleContainer backing,snapshot;
        private final boolean loot;
        private final Inventory receiver;
        Inspection(int id,Inventory viewer,Walker target,SimpleContainer backing,BooleanSupplier access,BooleanSupplier extract,boolean loot){
            this(id,viewer,target,backing,access,extract,loot,new SimpleContainer(loot?45:36));
        }
        private Inspection(int id,Inventory viewer,Walker target,SimpleContainer backing,BooleanSupplier access,
                           BooleanSupplier extract,boolean loot,SimpleContainer snapshot){
            super(loot?MenuType.GENERIC_9x5:MenuType.GENERIC_9x4,id,viewer,snapshot,loot?5:4);
            this.target=target;this.access=access;this.extract=extract;this.backing=backing;this.snapshot=snapshot;
            this.receiver=viewer;this.loot=loot;
            refresh();
        }
        private ItemStack getActual(int slot){
            return slot<36?backing.getItem(slot):slot-36<GEAR.length?target.getItemBySlot(GEAR[slot-36]):ItemStack.EMPTY;
        }
        private void setActual(int slot,ItemStack stack){
            if(slot<36){backing.setItem(slot,stack);backing.setChanged();}
            else target.setItemSlot(GEAR[slot-36],stack);
        }
        private void refresh(){
            if(!access.getAsBoolean())return;
            for(int slot=0;slot<snapshot.getContainerSize();slot++){
                var actual=getActual(slot);
                if(!ItemStack.matches(actual,snapshot.getItem(slot)))snapshot.setItem(slot,actual.copy());
            }
        }
        @Override public boolean stillValid(Player viewer){
            return viewer==receiver.player&&access.getAsBoolean()&&(!loot||extract.getAsBoolean());
        }
        @Override public void broadcastChanges(){refresh();super.broadcastChanges();}
        @Override public void clicked(int slot,int button,ClickType action,Player viewer){
            if(action==ClickType.QUICK_MOVE&&(button==0||button==1))quickMoveStack(viewer,slot);
            // No cursor swaps, insertion, cloning, drag, pickup or extraction from player's displayed bottom rows.
        }
        private record SlotWrite(int index,ItemStack before,ItemStack after){}
        @Override public ItemStack quickMoveStack(Player viewer,int slot){
            if(!loot||slot<0||slot>=36+GEAR.length||viewer!=receiver.player||
                !(viewer instanceof ServerPlayer server)||server.containerMenu!=this||
                !extract.getAsBoolean()||!getCarried().isEmpty())return ItemStack.EMPTY;
            var actual=getActual(slot);
            if(actual.isEmpty()||!ItemStack.matches(actual,snapshot.getItem(slot)))return ItemStack.EMPTY;
            var original=actual.copy();
            var writes=new ArrayList<SlotWrite>();
            int remaining=original.getCount();
            // Match vanilla ordering: merge existing compatible stacks first, then fill empty carry slots.
            // No destination is changed while planning, and armor/offhand slots of the viewer are never considered.
            for(boolean emptyPass:new boolean[]{false,true})for(int i=0;i<36&&remaining>0;i++){
                var old=receiver.getItem(i);
                if(emptyPass?!old.isEmpty():old.isEmpty()||!ItemStack.isSameItemSameComponents(original,old))continue;
                int n=LensInspectionPolicy.acceptedCount(old.getCount(),
                    Math.min(original.getMaxStackSize(),receiver.getMaxStackSize()),remaining);
                if(n==0)continue;
                writes.add(new SlotWrite(i,old.copy(),original.copyWithCount(old.getCount()+n)));
                remaining-=n;
            }
            if(writes.isEmpty()||!extract.getAsBoolean()||!ItemStack.matches(getActual(slot),original)||
                writes.stream().anyMatch(w->!ItemStack.matches(receiver.getItem(w.index),w.before)))return ItemStack.EMPTY;
            // Debit the authoritative NPC slot before crediting the prevalidated player slots.
            var remainder=remaining==0?ItemStack.EMPTY:original.copyWithCount(remaining);
            setActual(slot,remainder);
            if(!ItemStack.matches(getActual(slot),remainder))return ItemStack.EMPTY;
            for(var write:writes)receiver.setItem(write.index,write.after);
            receiver.setChanged();
            broadcastChanges();
            return original.copyWithCount(original.getCount()-remaining);
        }
    }
}

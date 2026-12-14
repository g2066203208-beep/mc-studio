package dev.realwalkers.currency;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/** Value is stored only on the equipped stack: theft/transfer of that stack transfers the full balance. */
@EventBusSubscriber(modid="realwalkers")
public final class AngelWallet {
    static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("realwalkers","angel_wallet");
    private static final String SLOT="angel_wallet";
    private static final String BALANCE="GodoneAngelCoinUnits";
    private AngelWallet(){}
    public static long balance(ItemStack wallet){
        return Math.max(0L,wallet.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getLong(BALANCE));
    }
    private static boolean isWallet(ItemStack stack) {
        return stack.getCount()==1 && stack.is(BuiltInRegistries.ITEM.get(ID));
    }
    public static ItemStack equipped(Player player){
        if(!ModList.get().isLoaded("curios"))return ItemStack.EMPTY;
        var active=CuriosAccess.active(player);
        return active==null?ItemStack.EMPTY:active.wallet;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void pickup(ItemEntityPickupEvent.Pre event) {
        if(!(event.getPlayer() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() ||
            event.canPickup()==TriState.FALSE || !ModList.get().isLoaded("curios"))return;
        var entity=event.getItemEntity();
        var stack=entity.getItem();
        if(entity.isRemoved() || entity.hasPickUpDelay() ||
                (entity.getTarget()!=null&&!entity.getTarget().equals(player.getUUID())))return;
        var active=CuriosAccess.active(player);
        if(active==null || !active.deposit(stack))return;
        int count=stack.getCount();
        event.setCanPickup(TriState.FALSE);
        player.take(entity,count);
        stack.setCount(0);
        entity.discard();
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer p)||!p.isAlive()||p.isSpectator()
              ||p.tickCount%10!=0||!ModList.get().isLoaded("curios"))return;
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++){
            var stack=inv.getItem(i);
            if(!(stack.getItem() instanceof AngelCoins.Coin))continue;
            var active=CuriosAccess.active(p);
            if(active==null)return;
            if(active.deposit(stack))inv.setItem(i,ItemStack.EMPTY);
        }
    }
    private static final class CuriosAccess {
        static Equipped active(Player actor){
            var found=CuriosApi.getCuriosInventory(actor).orElse(null);
            if(found==null||!found.isSlotActive(SLOT,0))return null;
            var slot=found.getStacksHandler(SLOT).orElse(null);
            if(slot==null||slot.getStacks().getSlots()<1)return null;
            var wallet=slot.getStacks().getStackInSlot(0);
            return isWallet(wallet)?new Equipped(slot.getStacks(),wallet):null;
        }
    }
    private record Equipped(IDynamicStackHandler slots,ItemStack wallet) {
        boolean deposit(ItemStack coins){
            if(coins.isEmpty()||!(coins.getItem() instanceof AngelCoins.Coin coin)||
                slots.getStackInSlot(0)!=wallet)return false;
            final long newValue;
            try {newValue=AngelCoinValue.deposit(balance(wallet),coin.tier,coins.getCount());}
            catch(ArithmeticException saturated){return false;}
            var changed=wallet.copy();
            CustomData.update(DataComponents.CUSTOM_DATA,changed,tag->tag.putLong(BALANCE,newValue));
            slots.setStackInSlot(0,changed);
            return ItemStack.matches(slots.getStackInSlot(0),changed);
        }
    }
}

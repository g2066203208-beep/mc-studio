package dev.realwalkers;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Optional Farmer's Delight adapter: real pot, ingredients, cooking ticks, and bowls. */
final class NativeSupperPot {
    static final ResourceLocation ID=ResourceLocation.parse("farmersdelight:cooking_pot");
    static final ResourceLocation MUSHROOM=ResourceLocation.parse("farmersdelight:cooking/mushroom_stew");
    static final List<Item> RECIPE=List.of(Items.BROWN_MUSHROOM,Items.RED_MUSHROOM,Items.BOWL);
    private NativeSupperPot(){}
    static Item item(){return BuiltInRegistries.ITEM.get(ID);}
    static boolean place(ServerLevel l,Walker w,BlockPos pos){
        if(!l.getBlockState(pos).isAir()||w.distanceToSqr(pos.getCenter())>9||
                !(w.getMainHandItem().getItem() instanceof BlockItem b)||!w.getMainHandItem().is(item()))return false;
        var ctx=new DirectionalPlaceContext(l,pos,Direction.NORTH,w.getMainHandItem(),Direction.UP);
        if(!ctx.getClickedPos().equals(pos)||!b.place(ctx).consumesAction())return false;
        var be=l.getBlockEntity(pos);
        if(be==null)return false;
        be.getPersistentData().putUUID("GodoneSupperOwner",w.getUUID());be.setChanged();
        w.swing(InteractionHand.MAIN_HAND,true);return true;
    }
    static ItemStackHandler inventory(ServerLevel l,Walker w,BlockPos pos){
        var be=l.getBlockEntity(pos);
        if(be==null||!be.getPersistentData().hasUUID("GodoneSupperOwner")||
                !be.getPersistentData().getUUID("GodoneSupperOwner").equals(w.getUUID()))return null;
        try{return (ItemStackHandler)be.getClass().getMethod("getInventory").invoke(be);}
        catch(ReflectiveOperationException|ClassCastException ex){return null;}
    }
    static boolean add(ServerLevel l,Walker w,BlockPos pos,int stage){
        var in=inventory(l,w,pos);
        if(in==null||stage<0||stage>=RECIPE.size()||!w.getMainHandItem().is(RECIPE.get(stage))||
                l.getRecipeManager().byKey(MUSHROOM).isEmpty())return false;
        int slot=stage<2?stage:7;
        var stack=w.getMainHandItem();
        if(!in.insertItem(slot,stack.copy(),true).isEmpty())return false;
        in.insertItem(slot,stack.copy(),false);stack.shrink(1);w.swing(InteractionHand.MAIN_HAND,true);return true;
    }
    static ItemStack serve(ServerLevel l,Walker w,BlockPos pos){
        var in=inventory(l,w,pos);
        if(in==null||!in.getStackInSlot(8).is(Items.MUSHROOM_STEW))return ItemStack.EMPTY;
        return in.extractItem(8,1,false);
    }
    static boolean pack(ServerLevel l,Walker w,BlockPos pos){
        var in=inventory(l,w,pos);
        if(in==null)return false;
        for(int i=0;i<in.getSlots();i++)if(!in.getStackInSlot(i).isEmpty())return false;
        return l.removeBlock(pos,false);
    }
}

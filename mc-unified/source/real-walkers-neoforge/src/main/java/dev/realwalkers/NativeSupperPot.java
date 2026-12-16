package dev.realwalkers;

import java.util.*;
import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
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
        if(!l.getBlockState(pos).isAir()||w.distanceToSqr(pos.getCenter())>20.25||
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
    record Plan(ResourceLocation recipe,List<Item> clicks,Item output,boolean bowl){}
    static Plan choose(ServerLevel l,List<ItemStack> carried,int servings){
        var recipes=new ArrayList<>(l.getRecipeManager().getRecipes());
        recipes.sort(Comparator.<net.minecraft.world.item.crafting.RecipeHolder<?>>comparingInt(
            r->r.id().equals(MUSHROOM)?0:1).thenComparing(r->r.id().toString()));
        for(var entry:recipes){
            var recipe=entry.value();
            if(!ResourceLocation.parse("farmersdelight:cooking").equals(BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType())))continue;
            var result=recipe.getResultItem(l.registryAccess());
            var ingredients=recipe.getIngredients();
            if(ingredients.isEmpty()||ingredients.size()>6||result.isEmpty()||!result.has(DataComponents.FOOD))continue;
            try{
                var container=(ItemStack)recipe.getClass().getMethod("getOutputContainer").invoke(recipe);
                var available=new LinkedHashMap<Item,Integer>();
                for(var x:carried)if(!x.isEmpty())available.merge(x.getItem(),x.getCount(),Integer::sum);
                var clicks=new ArrayList<Item>();
                if(!container.isEmpty()&&available.getOrDefault(container.getItem(),0)<servings)continue;
                if(!container.isEmpty())available.merge(container.getItem(),-servings,Integer::sum);
                for(var ingredient:ingredients){
                    var found=available.entrySet().stream().filter(x->x.getValue()>=servings&&ingredient.test(new ItemStack(x.getKey())))
                        .map(Map.Entry::getKey).findFirst().orElse(Items.AIR);
                    if(found==Items.AIR)break;
                    clicks.add(found);available.merge(found,-servings,Integer::sum);
                }
                if(clicks.size()!=ingredients.size())continue;
                if(!container.isEmpty())clicks.add(container.getItem());
                return new Plan(entry.id(),List.copyOf(clicks),result.getItem(),!container.isEmpty());
            }catch(ReflectiveOperationException|ClassCastException ignored){}
        }
        return null;
    }
    private record MenuClick(AbstractContainerMenu menu,FakePlayer clicker){}
    private static MenuClick open(ServerLevel l,Walker w,BlockPos pos){
        if(w.isSleeping()||!w.isAlive()||w.distanceToSqr(pos.getCenter())>20.25||inventory(l,w,pos)==null||
                !(l.getBlockEntity(pos) instanceof MenuProvider provider))return null;
        UUID id=UUID.nameUUIDFromBytes(("godone/camp-kitchen/"+w.getUUID()).getBytes(StandardCharsets.UTF_8));
        // This owner only supplies the Player parameter the stock menu API requires.
        // It is never registered as an in-world player or used as an inventory source.
        var clicker=FakePlayerFactory.get(l,new GameProfile(id,"GodoneKitchen"));
        clicker.moveTo(w.getX(),w.getY(),w.getZ(),w.getYRot(),w.getXRot());
        var menu=provider.createMenu(0,clicker.getInventory(),clicker);
        return menu!=null&&menu.slots.size()>=9&&menu.stillValid(clicker)?new MenuClick(menu,clicker):null;
    }
    static boolean add(ServerLevel l,Walker w,BlockPos pos,Plan plan,int stage){
        if(plan==null||stage<0||stage>=plan.clicks().size()||!w.getMainHandItem().is(plan.clicks().get(stage))||
                l.getRecipeManager().byKey(plan.recipe()).isEmpty())return false;
        var click=open(l,w,pos);if(click==null)return false;
        int slot=plan.bowl()&&stage==plan.clicks().size()-1?7:stage;
        var actual=w.getMainHandItem();var unit=actual.copyWithCount(1);
        var target=click.menu().getSlot(slot);
        if(!target.mayPlace(unit)||target.hasItem()&&!ItemStack.isSameItemSameComponents(target.getItem(),unit))return false;
        click.menu().setCarried(unit);
        click.menu().clicked(slot,0,ClickType.PICKUP,click.clicker());
        boolean used=click.menu().getCarried().isEmpty();
        click.menu().setCarried(ItemStack.EMPTY);
        if(used){actual.shrink(1);w.swing(InteractionHand.MAIN_HAND,true);}
        return used;
    }
    static ItemStack serve(ServerLevel l,Walker w,BlockPos pos,Plan plan){
        if(plan==null)return ItemStack.EMPTY;
        var click=open(l,w,pos);if(click==null||!click.menu().getSlot(8).getItem().is(plan.output()))return ItemStack.EMPTY;
        click.menu().clicked(8,0,ClickType.PICKUP,click.clicker());
        var output=click.menu().getCarried();click.menu().setCarried(ItemStack.EMPTY);
        if(!output.isEmpty())w.swing(InteractionHand.MAIN_HAND,true);
        return output;
    }
    static boolean pack(ServerLevel l,Walker w,BlockPos pos){
        var in=inventory(l,w,pos);
        if(in==null)return false;
        for(int i=0;i<in.getSlots();i++)if(!in.getStackInSlot(i).isEmpty())return false;
        return l.removeBlock(pos,false);
    }
}

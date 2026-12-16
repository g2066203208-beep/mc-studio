package dev.realwalkers;

import java.util.*;
import dev.realwalkers.transport.Handcart;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/** Discovers attached cargo only. Never searches by owner, unpacks loot or opens a menu. */
final class GateCargo {
    enum Result { CLEAR, RESTRICTED, UNAVAILABLE }
    private GateCargo(){}
    private static String mod(Entity e){return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace();}
    private static boolean from(Entity e,String name){return e!=null&&mod(e).equals(name);}
    private static final ClassValue<Optional<java.lang.reflect.Method>> AST_TOW=new ClassValue<>(){
        @Override protected Optional<java.lang.reflect.Method> computeValue(Class<?> type){return method(type,"getPulling");}
    };
    private static final ClassValue<Optional<java.lang.reflect.Method>> TW_CARGO=new ClassValue<>(){
        @Override protected Optional<java.lang.reflect.Method> computeValue(Class<?> type){return method(type,"getItems");}
    };
    private static Optional<java.lang.reflect.Method> method(Class<?> type,String name){
        try{return Optional.of(type.getMethod(name));}
        catch(NoSuchMethodException ex){return Optional.empty();}
    }
    static List<Entity> attached(ServerLevel level,LivingEntity actor){
        var out=new LinkedHashSet<Entity>();
        Entity mount=actor.getVehicle();
        if(mount!=null&&mount.isAlive()&&holdsCargo(mount))out.add(mount);
        if(actor instanceof Walker npc && Handcart.ownsCart(npc)){
            var nearby=level.getEntitiesOfClass(Handcart.class,actor.getBoundingBox().inflate(10,3,10),c->c.isAlive()&&c.attachedTo(npc));
            out.addAll(nearby);
        }
        var near=level.getEntities(actor,actor.getBoundingBox().inflate(10,3,10),e->
            e.isAlive()&&(e instanceof AbstractChestedHorse||from(e,"astikorcartsredux")));
        near.sort(Comparator.comparingDouble((Entity e)->actor.distanceToSqr(e)).thenComparing(Entity::getUUID));
        for(var e:near){
            if(e instanceof AbstractChestedHorse horse){
                if(horse.hasChest()&&((Leashable)horse).getLeashHolder()==actor)out.add(e);
            }else if(holdsCargo(e)){
                try{
                    var accessor=AST_TOW.get(e.getClass());
                    if(accessor.isEmpty())continue;
                    Object puller=accessor.get().invoke(e);
                    if(puller==actor||mount!=null&&puller==mount)out.add(e);
                }catch(ReflectiveOperationException ignored){} // no reflective name/ownership guess
            }
        }
        return List.copyOf(out);
    }
    private static boolean holdsCargo(Entity e){
        if(e instanceof AbstractChestedHorse h)return h.hasChest();
        if(e instanceof Handcart)return true;
        return e instanceof Container||e instanceof ContainerEntity||
            from(e,"trotting_wagons")&&TW_CARGO.get(e.getClass()).isPresent()||
            e.getCapability(Capabilities.ItemHandler.ENTITY)!=null;
    }
    static Result examine(Entity e,Predicate<ItemStack> prohibited){
        if(!e.isAlive())return Result.UNAVAILABLE;
        if(e instanceof Handcart cart)return cart.anyCargo(prohibited)?Result.RESTRICTED:Result.CLEAR;
        if(e instanceof AbstractChestedHorse h)return h.hasChest()?scan(h.getInventory(),prohibited):Result.UNAVAILABLE;
        // Read raw stacks, not getItem() (which can unpack an unopened loot table).
        if(e instanceof ContainerEntity c){
            if(c.getLootTable()!=null)return Result.UNAVAILABLE;
            return scan(c.getItemStacks(),prohibited);
        }
        if(e instanceof Container c)return scan(c,prohibited);
        if(from(e,"trotting_wagons")){
            try{
                var method=TW_CARGO.get(e.getClass());
                if(method.isPresent()&&method.get().invoke(e) instanceof IItemHandler h)return scan(h,prohibited);
                if(method.isPresent())return Result.UNAVAILABLE;
            }catch(ReflectiveOperationException ignored){return Result.UNAVAILABLE;}
        }
        var handler=e.getCapability(Capabilities.ItemHandler.ENTITY);
        return handler==null?Result.UNAVAILABLE:scan(handler,prohibited);
    }
    static Result scan(Container inventory,Predicate<ItemStack> prohibited){
        for(int i=0;i<inventory.getContainerSize();i++)if(prohibited.test(inventory.getItem(i)))return Result.RESTRICTED;
        return Result.CLEAR;
    }
    static Result scan(Iterable<ItemStack> inventory,Predicate<ItemStack> prohibited){
        for(var item:inventory)if(prohibited.test(item))return Result.RESTRICTED;
        return Result.CLEAR;
    }
    static Result scan(IItemHandler inventory,Predicate<ItemStack> prohibited){
        for(int i=0;i<inventory.getSlots();i++)if(prohibited.test(inventory.getStackInSlot(i)))return Result.RESTRICTED;
        return Result.CLEAR;
    }
}

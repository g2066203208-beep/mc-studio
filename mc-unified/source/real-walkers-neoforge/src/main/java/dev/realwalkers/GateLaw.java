package dev.realwalkers;

import java.util.*;
import dev.realwalkers.work.WorkerInventory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/** Non-mutating checkpoint evidence. A tagged item can stop entry, but cannot by itself seize goods or authorize custody. */
final class GateLaw {
    record Finding(ItemStack stack,UUID container){}
    record Verdict(boolean held,String reply){}
    private GateLaw(){}
    static List<Finding> inspectPack(ServerLevel level,Walker actor){
        if(actor.level()!=level||!((Object)actor instanceof WorkerInventory inventory))return List.of();
        var out=new ArrayList<Finding>();
        GateCargo.scan(inventory.realwalkersWorkInventory(),stack->{observe(out,stack,actor.getUUID());return false;});
        return List.copyOf(out);
    }
    static Optional<List<Finding>> inspectCargo(ServerLevel level,Walker actor,Entity cargo){
        if(cargo.level()!=level||!GateCargo.attached(level,actor).contains(cargo))return Optional.empty();
        var out=new ArrayList<Finding>();
        var status=GateCargo.examine(cargo,stack->{observe(out,stack,cargo.getUUID());return false;});
        return status==GateCargo.Result.UNAVAILABLE?Optional.empty():Optional.of(List.copyOf(out));
    }
    private static void observe(List<Finding> out,ItemStack item,UUID container){
        if(!item.isEmpty()&&item.is(CityGateInspection.PROHIBITED))out.add(new Finding(item.copy(),container));
    }
    static Verdict resolve(ServerLevel level,String town,Walker guard,Walker actor,List<Finding> observed){
        return new Verdict(false,observed.isEmpty()?"":"这批物品属于限制货物，不能过关。请带回本侧。");
    }
}

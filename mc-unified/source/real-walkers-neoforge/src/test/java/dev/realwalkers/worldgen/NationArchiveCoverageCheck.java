package dev.realwalkers.worldgen;

import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import dev.realwalkers.worldgen.NationLayoutPlanner.Cell;
import dev.realwalkers.worldgen.NationLayoutPlanner.Ground;

public final class NationArchiveCoverageCheck {
    public static void main(String[] args) {
        var saved=new CompoundTag();
        saved.putInt("Format",1);
        saved.putIntArray("Cells",new int[]{-80,-20,103,23<<2|3,51,5,77,20<<2|3});
        var loaded=NationSurveyCoverage.load(saved,null);
        var west=new Cell(-80,-20);
        var east=new Cell(51,5);
        var before=loaded.snapshot();
        if(loaded.window(west,24).containsKey(east)||before.size()!=2||!before.containsKey(east))
            throw new AssertionError("full archive lost a distant chunk");
        loaded.record(Map.of(east,new Ground(75,.8,true,true)));
        if(before.get(east).elevation()!=77||loaded.snapshot().get(east).elevation()!=75)
            throw new AssertionError("archived copy was mutable while solver could read it");
        var roundTrip=NationSurveyCoverage.load(loaded.save(new CompoundTag(),null),null);
        if(!loaded.snapshot().equals(roundTrip.snapshot()))
            throw new AssertionError("saved archive could not be replayed");
        System.out.println("Archive spans distant windows, snapshot stays frozen, NBT reload unchanged.");
    }
}

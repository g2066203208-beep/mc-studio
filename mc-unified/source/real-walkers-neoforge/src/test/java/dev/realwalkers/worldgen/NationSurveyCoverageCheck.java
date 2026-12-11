package dev.realwalkers.worldgen;

import dev.realwalkers.worldgen.NationLayoutPlanner.Cell;
import dev.realwalkers.worldgen.NationLayoutPlanner.Ground;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;

public final class NationSurveyCoverageCheck {
    public static void main(String[] args) {
        var observed = new NationSurveyCoverage();
        var left = new Cell(-15, 2);
        var right = new Cell(15, 3);
        var dry = new Ground(88, .8, true, true);
        var wet = new Ground(64, .20, false, true);
        observed.record(Map.of(left,dry));
        observed.record(Map.of(right,wet));
        var origin = new Cell(0,0);
        check(observed.window(origin,24).size() == 2,"separate surveys merge");
        check(observed.window(origin,10).isEmpty(),"window clips by requested radius");
        var loaded = NationSurveyCoverage.load(observed.save(new CompoundTag(),null),null);
        check(loaded.window(origin,24).equals(Map.of(left,dry,right,wet)),"load preserves flags, heights, and negative coordinates");
        observed.record(Map.of(left,wet));
        check(observed.window(origin,24).get(left).equals(wet),"new observations replace older terrain");
        Map<Cell,Ground> many = new HashMap<>();
        for(int x = 0; x < 17_000; x++) many.put(new Cell(x,0),dry);
        observed.record(many);
        check(observed.window(origin,20_000).size() == 16_384,"coverage cap");
        check(!observed.window(origin,20_000).containsKey(left),"oldest observation is evicted");
        System.out.println("Nation survey coverage: 6 checks passed");
    }
    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }
}

package dev.realwalkers.worldgen;

import java.util.HashMap;
import dev.realwalkers.worldgen.NationLayoutPlanner.*;

public final class NationLinkBudgetCheck {
    private static void require(boolean condition){if(!condition)throw new AssertionError("link budget");}
    private static Ground at(int y){return new Ground(y,1,true,true);}
    public static void main(String[] args){
        var rules=Rules.firstRegion();
        var a=new Cell(10,23);var b=new Cell(51,69);
        var limit=NationLayoutPlanner.linkBudget(a,at(1330),b,at(1719),rules,true);
        require(limit.limit()==LinkLimit.CLIMB_LIMIT&&limit.horizontalHops()==87&&limit.maxHops()==93&&limit.elevationChange()==389);
        require(NationLayoutPlanner.linkBudget(a,at(1330),new Cell(65,65),at(1330),rules,true).limit()==LinkLimit.HORIZONTAL_LIMIT);
        require(NationLayoutPlanner.linkBudget(a,at(1330),new Cell(40,23),at(1609),rules,true).limit()==LinkLimit.CLIMB_LIMIT);
        require(NationLayoutPlanner.linkBudget(a,at(1330),b,at(1600),rules,true).limit()==LinkLimit.TERRAIN_COST_LIMIT);
        require(NationLayoutPlanner.linkBudget(a,at(1330),new Cell(48,55),at(1430),rules,true).limit()==LinkLimit.WITHIN_BUDGET);
        var terrain=new HashMap<Cell,Ground>();
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            terrain.put(new Cell(x,z),at(100));
            terrain.put(new Cell(x+32,z),at(130));
            terrain.put(new Cell(x+58,z+20),at(700));
        }
        var pairs=NationLayoutPlanner.shortlistCapitalPairs(terrain,rules,4);
        require(pairs.size()==1&&pairs.getFirst().budget().elevationChange()==30);
        System.out.println("Actual 389 rise rejected; horizontal, parity, terrain-cost and safer alternate pair checked.");
    }
}

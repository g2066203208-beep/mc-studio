package dev.realwalkers.worldgen;

import java.util.*;
import dev.realwalkers.worldgen.NationLayoutPlanner.*;

public final class NationLayoutPlannerCheck {
    public static void main(String[] args) {
        Map<Cell,Ground> ground = new HashMap<>();
        for (int x = -40; x <= 40; x++) for (int z = -26; z <= 26; z++) {
            boolean dry = x < 8 || x > 10 || z == 0;
            ground.put(new Cell(x,z), new Ground(68 + Math.abs(z) / 6, .95, dry, true));
        }
        Rules rules = Rules.firstRegion();
        Plan result = NationLayoutPlanner.plan(ground, new Cell(-2,0), rules, 162601);
        require(result.complete() && result.places().size()==5 && result.roads().size()==4, "two capitals, three towns, connected");
        for (Route road : result.roads()) {
            for (int i=1; i<road.waypoints().size(); i++) {
                Cell a=road.waypoints().get(i-1), b=road.waypoints().get(i);
                require(Math.abs(a.x()-b.x()) + Math.abs(a.z()-b.z())==1, "no jumped cells");
                require(ground.get(b).dry() && Math.abs(ground.get(a).elevation()-ground.get(b).elevation())<=3, "dry gentle corridor");
            }
        }
        List<Place> capitals=result.places().stream().filter(Place::capital).toList();
        require(Math.hypot(capitals.get(0).at().x()-capitals.get(1).at().x(),capitals.get(0).at().z()-capitals.get(1).at().z())*16>=480, "minimum capital gap");
        var backwards = new LinkedHashMap<Cell,Ground>();
        var all = new ArrayList<>(ground.entrySet());
        Collections.reverse(all);
        all.forEach(e -> backwards.put(e.getKey(),e.getValue()));
        require(result.equals(NationLayoutPlanner.plan(backwards,new Cell(-2,0),rules,162601)), "deterministic despite insertion order");
        Map<Cell,Ground> islands = new HashMap<>();
        for (int x=0;x<12;x++) for(int z=0;z<12;z++) {
            islands.put(new Cell(x,z), new Ground(72,1,true,true));
            islands.put(new Cell(x+45,z), new Ground(74,1,true,true));
        }
        Plan blocked=NationLayoutPlanner.plan(islands,new Cell(5,5),rules,162601);
        require(blocked.missingCapitals()==1 && blocked.roads().stream().noneMatch(r -> r.waypoints().stream().anyMatch(c -> c.x()>11)), "does not fake an isolated capital");
        Map<Cell,Ground> braided = new HashMap<>();
        for (int x=0;x<9;x++) for(int z=0;z<9;z++)
            braided.put(new Cell(x,z),new Ground(125,1,true,true));
        for (int x=22;x<66;x++) for(int z=0;z<9;z++)
            braided.put(new Cell(x,z),new Ground(74,.95,true,true));
        Plan paired=NationLayoutPlanner.plan(braided,new Cell(4,4),rules,162601);
        require(paired.missingCapitals()==0 && paired.places().getFirst().at().x()>=22,
            "prefer a valley with a real sister-city route over the preferred isolated plateau");
        System.out.println("Nation survey: spacing, connected dry corridors, deterministic selection and disconnected-island rejection passed.");
    }
    private static void require(boolean yes,String reason){if(!yes)throw new AssertionError(reason);}
}

package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.util.List;

/** Lifecycle bridge for the integrated singleplayer client. Remote multiplayer would need a plan payload. */
final class CityBoundaryState {
    private CityBoundaryState(){}
    record Snapshot(List<CityChunkBoundary.Segment> boundaries,List<CityChunkBoundary.Segment> foundingCity){}
    private static volatile Snapshot current=new Snapshot(List.of(),List.of());
    static Snapshot snapshot(){return current;}
    static void clear(){current=new Snapshot(List.of(),List.of());}
    static void useLayout(String json,long expectedSeed){
        if(json.length()>8_000_000)throw new IllegalArgumentException("Oversize layout");
        var root=JsonParser.parseString(json).getAsJsonObject();
        if(!"LAYOUT_ONLY".equals(root.get("phase").getAsString()))throw new IllegalArgumentException("Unknown layout phase");
        var plan=new Gson().fromJson(root.get("plan"),CityPlanner.Plan.class);
        if(plan.seed()!=expectedSeed || !plan.deferred().isEmpty() || plan.cities().size()>16)
            throw new IllegalArgumentException("Layout does not match this world or is incomplete");
        // The first city follows the generation plan's configured order; no fixed city coordinates.
        var first=plan.cities().isEmpty()?List.<CityPlanner.City>of():List.of(plan.cities().getFirst());
        current=new Snapshot(CityChunkBoundary.from(plan),
            CityChunkBoundary.from(new CityPlanner.Plan(plan.seed(),first,List.of())));
        LogUtils.getLogger().info("GODONE_CITY_BOUNDARY plan_edges={} founding_edges={} segment_blocks=16 no_block_writes=true",current.boundaries().size(),current.foundingCity().size());
    }
}

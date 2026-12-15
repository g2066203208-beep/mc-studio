package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.util.List;

/** Lifecycle bridge for the integrated singleplayer client. Remote multiplayer would need a plan payload. */
final class CityBoundaryState {
    private CityBoundaryState(){}
    record EmblemEdge(CityChunkBoundary.Segment segment,int elevation){}
    record Snapshot(List<CityChunkBoundary.Segment> boundaries,List<EmblemEdge> foundingCity){}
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
        var grade=new java.util.HashMap<CityPlanner.Point,Integer>();
        if(!first.isEmpty())for(var cell:first.getFirst().cells())grade.put(cell.point(),cell.elevation());
        var levels=new java.util.ArrayList<EmblemEdge>();
        if(!first.isEmpty())for(var e:first.getFirst().enclosure()){
            int x=e.point().x()*16,z=e.point().z()*16;
            var segment=switch(e.side()){
                case NORTH -> new CityChunkBoundary.Segment(x,z,x+16,z,-1);
                case SOUTH -> new CityChunkBoundary.Segment(x,z+16,x+16,z+16,1);
                case EAST -> new CityChunkBoundary.Segment(x+16,z,x+16,z+16,-1);
                case WEST -> new CityChunkBoundary.Segment(x,z,x,z+16,1);
            };
            levels.add(new EmblemEdge(segment,grade.get(e.point())));
        }
        current=new Snapshot(CityChunkBoundary.from(plan),List.copyOf(levels));
        LogUtils.getLogger().info("GODONE_CITY_BOUNDARY plan_edges={} founding_edges={} segment_blocks=16 no_block_writes=true",current.boundaries().size(),current.foundingCity().size());
    }
}

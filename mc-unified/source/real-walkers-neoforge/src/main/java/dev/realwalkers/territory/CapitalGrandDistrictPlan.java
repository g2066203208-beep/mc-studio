package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Place land-hungry monuments first, then spend the remaining frontage on enclosed stone urban blocks. */
public final class CapitalGrandDistrictPlan {
    private CapitalGrandDistrictPlan(){}
    public enum Landmark { GREAT_HALL, GUILD_MARKET }
    public record Monument(Landmark type,Cell anchor,Side face,Set<Cell> footprint,Set<Cell> apron){}
    public record House(Cell cell,Side face,boolean shop){}
    public record Plan(List<Monument> landmarks,List<House> homes,Set<Cell> promenades,Set<Cell> courts,Set<Cell> retired){}
    private record Candidate(Monument monument,List<Cell> road,int score){}
    public static Plan plan(long seed,Map<Cell,Survey> land,Set<Cell> occupied,Set<Cell> traffic,Cell center,Set<Cell> renewables){
        var room=new TreeSet<Cell>();for(var a:land.values())if(a.use()==Use.VACANT&&!occupied.contains(a.cell())&&!traffic.contains(a.cell()))room.add(a.cell());
        var park=new TreeSet<Cell>(occupied);var streets=new TreeSet<Cell>(traffic);var publicWalk=new TreeSet<Cell>();
        var spare=new TreeSet<Cell>(renewables);
        var retired=new TreeSet<Cell>();
        var monuments=new ArrayList<Monument>();
        for(var type:Landmark.values()){
            Candidate best=null;
            var choices=new TreeSet<Cell>(room);choices.addAll(spare);
            for(var origin:choices)for(var side:Side.values()){
                int w=type==Landmark.GREAT_HALL&&(side==Side.NORTH||side==Side.SOUTH)?3:2;
                int h=type==Landmark.GREAT_HALL&&(side==Side.WEST||side==Side.EAST)?3:2;
                var shape=new TreeSet<Cell>();for(int i=0;i<w;i++)for(int j=0;j<h;j++)shape.add(new Cell(origin.x()+i,origin.z()+j));
                if(!choices.containsAll(shape))continue;
                var apron=new TreeSet<Cell>();
                for(var c:shape)if(!shape.contains(c.move(side)))apron.add(c.move(side));
                if(apron.stream().anyMatch(c->!choices.contains(c)&&!streets.contains(c)))continue;
                var visited=new HashSet<Cell>();var merged=new LinkedHashSet<Cell>();
                for(var entry:apron){
                    var a=path(land,choices,entry,streets,shape);
                    if(a.isEmpty()){merged.clear();break;}
                    merged.addAll(a);visited.add(entry);
                }
                if(visited.size()!=apron.size()||merged.size()>8)continue;
                long replaced=java.util.stream.Stream.concat(shape.stream(),merged.stream()).distinct().filter(spare::contains).count();
                if(replaced>4)continue;
                int score=(int)replaced*27+merged.size()*3+CapitalOrganicStreets.distance(center,origin)*2+
                    Math.floorMod(CapitalOrganicStreets.noise(seed+type.ordinal()*500L,origin),4);
                var site=new Monument(type,origin,side,Set.copyOf(shape),Set.copyOf(apron));
                if(best==null||score<best.score())best=new Candidate(site,List.copyOf(merged),score);
            }
            if(best==null)throw new IllegalStateException("No free whole-chunk reserve for "+type);
            var site=best.monument();monuments.add(site);room.removeAll(site.footprint());park.addAll(site.footprint());
            for(var c:site.footprint())if(spare.remove(c))retired.add(c);
            for(var c:best.road()){
                boolean replacement=spare.remove(c);
                if(replacement)retired.add(c);
                if(room.remove(c)||replacement){streets.add(c);publicWalk.add(c);}
            }
        }
        int alleyBudget=Math.max(2,(room.size()+2)/4);
        for(int pass=0;pass<alleyBudget;pass++){
            Cell best=null;int n=0;
            for(var c:room){
                if(frontage(land,c,streets,seed)==null)continue;
                int closes=0;
                for(var s:Side.values()){
                    var a=c.move(s);
                    if(room.contains(a)&&frontage(land,a,streets,seed)==null)closes++;
                }
                if(closes>n){n=closes;best=c;}
            }
            if(best==null)break;
            room.remove(best);streets.add(best);publicWalk.add(best);
        }
        // A backed-up court is opened by a short walking route only when that route serves more
        // new doors than it removes. Existing player changes are checked later before retirement.
        for(int iteration=0;iteration<9;iteration++){
            List<Cell> best=List.of();int value=0;
            var choices=new TreeSet<Cell>(room);choices.addAll(spare);
            for(var c:room){
                if(frontage(land,c,streets,seed)!=null)continue;
                var a=path(land,choices,c,streets,Set.of());
                if(a.size()<3||a.size()>7)continue;
                long losses=a.stream().filter(spare::contains).count();if(losses>1)continue;
                var doors=new TreeSet<Cell>();
                for(var t:a)for(var s:Side.values()){
                    var n=t.move(s);
                    if(room.contains(n)&&!a.contains(n)&&frontage(land,n,streets,seed)==null)doors.add(n);
                }
                int score=doors.size()*3-a.size()-(int)losses*3;
                if(doors.size()>=2&&score>value){value=score;best=a;}
            }
            if(best.isEmpty())break;
            for(var c:best){
                boolean replacement=spare.remove(c);if(replacement)retired.add(c);
                if(room.remove(c)||replacement){publicWalk.add(c);streets.add(c);}
            }
        }
        var homes=new ArrayList<House>();var backCourts=new TreeSet<Cell>();
        for(var c:room){
            var f=frontage(land,c,streets,seed);
            if(f!=null)homes.add(new House(c,f,CapitalOrganicStreets.distance(c,center)<7));
            else backCourts.add(c);
        }
        return new Plan(List.copyOf(monuments),List.copyOf(homes),Set.copyOf(publicWalk),Set.copyOf(backCourts),Set.copyOf(retired));
    }
    private static Side frontage(Map<Cell,Survey> m,Cell p,Set<Cell> streets,long seed){
        var options=Arrays.stream(Side.values()).filter(s->streets.contains(p.move(s))&&CapitalOrganicStreets.seam(m,p,s)).toList();
        return options.isEmpty()?null:options.get(Math.floorMod(CapitalOrganicStreets.noise(seed,p),options.size()));
    }
    private static List<Cell> path(Map<Cell,Survey> m,Set<Cell> room,Cell start,Set<Cell> destinations,Set<Cell> forbidden){
        var q=new ArrayDeque<Cell>();var prior=new HashMap<Cell,Cell>();
        q.add(start);prior.put(start,start);
        while(!q.isEmpty()){
            var c=q.removeFirst();if(destinations.contains(c)){
                var route=new ArrayList<Cell>();
                for(var p=c;;p=prior.get(p)){
                    route.add(p);if(p.equals(start))return route;
                }
            }
            for(var s:Side.values()){
                var a=c.move(s);
                if(!forbidden.contains(a)&&(destinations.contains(a)||room.contains(a))&&CapitalOrganicStreets.seam(m,c,s)&&!prior.containsKey(a)){
                    prior.put(a,c);q.addLast(a);
                }
            }
        }
        return List.of();
    }
}

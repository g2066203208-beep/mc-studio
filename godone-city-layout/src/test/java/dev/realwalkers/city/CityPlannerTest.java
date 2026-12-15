package dev.realwalkers.city;
import java.util.*;

public final class CityPlannerTest {
    static void verify(boolean v,String m) { if(!v)throw new AssertionError(m); }
    public static void main(String[] args) {
        List<CityPlanner.Tile> tiles=new ArrayList<>();
        for(int x=-12;x<=12;x++) for(int z=-12;z<=12;z++)
            tiles.add(new CityPlanner.Tile(x,z,84+Math.floorMod(z,3),x==0 && z%3==0,x==-1 && z%3==1));
        List<CityPlanner.Request> requests=new ArrayList<>(List.of(
            new CityPlanner.Request("qicheng",-2,0,75),new CityPlanner.Request("workshop",1,0,58),
            new CityPlanner.Request("unknown",200,200,14)
        ));
        var first=CityPlanner.plan(112,requests,tiles);
        Collections.shuffle(tiles,new Random(406)); Collections.reverse(requests);
        verify(first.equals(CityPlanner.plan(112,requests,tiles)),"ordering changed the plan");
        verify(first.cities().size()==2 && first.deferred().equals(List.of("unknown")),"unsafe or partial city");
        Set<CityPlanner.Point> claimed=new HashSet<>();
        Set<CityPlanner.Point> approaches=new HashSet<>();
        int reserves=0;
        for(var city:first.cities()) {
            var bound=city.bounds();
            Set<CityPlanner.Point> footprint=new HashSet<>();
            for(var cell:city.cells()) {
                var p=cell.point();
                verify(claimed.add(p),"overlap"); footprint.add(p);
                verify(p.x()>=bound.minX() && p.x()<=bound.maxX() && p.z()>=bound.minZ() && p.z()<=bound.maxZ(),"bounds");
                if(p.x()==0 && p.z()%3==0) { verify(cell.use()==CityPlanner.Use.WATER_RESERVE,"water built over"); reserves++; }
                if(p.x()==-1 && p.z()%3==1) { verify(cell.use()==CityPlanner.Use.WOODLAND_RESERVE,"woods built over"); reserves++; }
            }
            verify(city.cells().size()==(city.id().equals("qicheng")?75:58),"target not satisfied");
            Set<CityPlanner.Point> visited=new HashSet<>();
            Queue<CityPlanner.Point> flood=new ArrayDeque<>();
            flood.add(city.anchor()); visited.add(city.anchor());
            Set<Set<Object>> expected=new HashSet<>();
            while(!flood.isEmpty()) {
                var p=flood.remove();
                for(var s:CityPlanner.Side.values()) {
                    var n=s.from(p);
                    if(!footprint.contains(n)) expected.add(Set.of(p,s));
                    else if(visited.add(n)) flood.add(n);
                }
            }
            verify(visited.equals(footprint),"disconnected city");
            for(var e:city.enclosure()) verify(expected.remove(Set.of(e.point(),e.side())),"extra or duplicate boundary edge");
            verify(expected.isEmpty(),"enclosure incomplete");
            verify(city.enclosure().contains(city.gate()) && !city.gate().surveyRequired(),"gate unsafe");
            approaches.add(city.gate().side().from(city.gate().point()));
        }
        verify(reserves>2,"protected reserves not exercised");
        verify(Collections.disjoint(approaches,claimed),"gate leads into another city");
        var one=new CityPlanner.Request("isolated",0,0,1);
        verify(CityPlanner.plan(0,List.of(one),List.of(new CityPlanner.Tile(0,0,84,false,false))).deferred().equals(List.of("isolated")),"gate inferred beyond known terrain");
        verify(CityPlanner.plan(0,List.of(one),List.of(new CityPlanner.Tile(0,0,84,true,false))).cities().isEmpty(),"aquatic footprint accepted");
        System.out.println("CityPlanner synthetic checks verified: ordering, assignment, exclusions, reserves, connectivity, bounds, gates, missing terrain");
    }
}

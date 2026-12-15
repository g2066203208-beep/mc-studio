package dev.realwalkers.city;
import java.util.*;

public final class CitySiteSelectorTest {
    static void require(boolean ok,String what) { if(!ok) throw new AssertionError(what); }
    public static void main(String[] args) {
        var ids=new ArrayList<>(List.of(new CitySiteSelector.Intent("first",40,18),
            new CitySiteSelector.Intent("second",42,18),new CitySiteSelector.Intent("unsupported",1000,18)));
        var tiles=new ArrayList<CityPlanner.Tile>();
        for(int cx:new int[]{-15,15}) for(int x=cx-5;x<=cx+5;x++) for(int z=-5;z<=5;z++)
            tiles.add(new CityPlanner.Tile(x,z,70+(z==5?1:0),z==-4,z==4));
        var a=CitySiteSelector.select(9373,ids,tiles);
        require(a.requests().size()==2 && a.plan().deferred().equals(List.of("unsupported")),"patch feasibility");
        for(var r:a.requests()) require(Math.abs(r.centerX())>8 && Math.abs(r.centerZ())<4,"center on unavailable/protected area");
        require(Math.abs(a.requests().getFirst().centerX()-a.requests().getLast().centerX())>=18,"spacing");
        Collections.shuffle(tiles,new Random(5)); Collections.reverse(ids);
        require(a.equals(CitySiteSelector.select(9373,ids,tiles)),"order stability");
        require(CitySiteSelector.select(0,ids,List.of()).plan().cities().isEmpty(),"empty terrain auto claimed");
        var allWater=tiles.stream().map(t->new CityPlanner.Tile(t.x(),t.z(),t.y(),true,false)).toList();
        require(CitySiteSelector.select(0,ids,allWater).plan().cities().isEmpty(),"water auto claimed");
        boolean dup=false;
        try { CitySiteSelector.select(1,List.of(ids.getFirst(),ids.getFirst()),tiles); }
        catch(IllegalArgumentException e) { dup=true; }
        require(dup,"duplicate stable ID");
        System.out.println("CitySiteSelector synthetic checks passed: spacing, supported dry sites, missing/all-water rejection, stable ID, shuffled stability");
    }
}

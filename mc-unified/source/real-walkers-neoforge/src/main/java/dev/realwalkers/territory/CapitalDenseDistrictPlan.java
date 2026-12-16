package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

public final class CapitalDenseDistrictPlan {
    private CapitalDenseDistrictPlan(){}
    public record Plot(Cell land,Side facing,boolean renewal,boolean shop,boolean passage){}
    public record Layout(List<Plot> buildings,Set<Cell> alleys){}
    public static Layout plan(long seed,Map<Cell,Survey> land,Plan p,List<CapitalDistrictLayout.Site> built,
                              Set<Cell> reserved,Cell core){
        var full=new HashSet<Cell>(reserved);
        for(var s:built)full.addAll(s.parcels());
        var free=new TreeSet<Cell>();
        for(var row:land.values())if(row.use()==Use.VACANT&&!full.contains(row.cell())&&!p.roads().containsKey(row.cell()))free.add(row.cell());
        var street=new TreeSet<Cell>(p.roads().keySet());
        var alleys=new TreeSet<Cell>();
        var mainRenewal=built.stream().filter(c->c.place()==Place.HOUSING&&c.parcels().size()==1&&CapitalOrganicStreets.distance(c.anchor(),core)<=6)
          .sorted(Comparator.comparingInt((CapitalDistrictLayout.Site s)->CapitalOrganicStreets.distance(s.anchor(),core))
              .thenComparingLong(s->CapitalOrganicStreets.noise(seed,s.anchor()))).toList();
        var reservedRenewal=new HashSet<Cell>();
        for(var x:mainRenewal.stream().limit(12).toList())reservedRenewal.add(x.anchor());
        var passages=new ArrayList<Plot>();
        for(var site:built){
            if(site.place()!=Place.HOUSING||site.parcels().size()!=1||reservedRenewal.contains(site.anchor()))continue;
            var through=site.facing().opposite();var yard=site.anchor().move(through);
            if(!free.contains(yard)||!CapitalOrganicStreets.seam(land,site.anchor(),through))continue;
            long neighbours=Arrays.stream(Side.values()).map(yard::move).filter(free::contains).count();
            if(neighbours==0||street.contains(yard))continue;
            passages.add(new Plot(site.anchor(),site.facing(),true,false,true));
            street.add(site.anchor());street.add(yard);alleys.add(yard);free.remove(yard);
            if(passages.size()>=10)break;
        }
        int target=Math.max(1,free.size()/3);
        for(int k=0;k<target;k++){
            Cell mouth=null;int best=1;
            for(var c:free){
                if(front(land,c,street,seed)==null)continue;
                int uncovered=0;
                for(var side:Side.values()){
                    var b=c.move(side);
                    if(free.contains(b)&&front(land,b,street,seed)==null)uncovered++;
                    for(var s:Side.values()){
                        var remote=b.move(s);
                        if(!remote.equals(c)&&free.contains(b)&&free.contains(remote)&&front(land,remote,street,seed)==null)uncovered++;
                    }
                }
                if(uncovered>best){best=uncovered;mouth=c;}
            }
            if(mouth==null)break;
            free.remove(mouth);street.add(mouth);alleys.add(mouth);
        }
        var plots=new ArrayList<Plot>(passages);
        for(var c:free){
            var d=front(land,c,street,seed);
            if(d!=null)plots.add(new Plot(c,d,false,CapitalOrganicStreets.distance(c,core)<=6,false));
        }
        // Compartmentalize the busiest frontages, leaving civic buildings and lower-density working yards intact.
        var donors=passages.stream().map(Plot::land).collect(java.util.stream.Collectors.toSet());
        mainRenewal.stream().filter(site->!donors.contains(site.anchor())).limit(30)
           .forEach(s->plots.add(new Plot(s.anchor(),s.facing(),true,false,false)));
        return new Layout(List.copyOf(plots),Set.copyOf(alleys));
    }
    private static Side front(Map<Cell,Survey> m,Cell at,Set<Cell> r,long s){
        var opts=Arrays.stream(Side.values()).filter(d->r.contains(at.move(d))&&CapitalOrganicStreets.seam(m,at,d)).toList();
        return opts.isEmpty()?null:opts.get(Math.floorMod(CapitalOrganicStreets.noise(s,at),opts.size()));
    }
}

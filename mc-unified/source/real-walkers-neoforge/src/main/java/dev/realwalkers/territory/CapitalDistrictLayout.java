package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Rotates native templates onto whole parcels. Civic buildings reserve their second parcel before infill. */
public final class CapitalDistrictLayout {
    private CapitalDistrictLayout(){}
    public record Site(Place place,Cell anchor,Set<Cell> parcels,Side facing,
       VillageCapitalBlueprints.Blueprint blueprint){}
    public static List<Site> sites(Plan plan,Map<Cell,Survey> survey){
        if(plan.status()!=Status.READY)throw new IllegalArgumentException("District plan is not ready: "+plan.status());
        var jobs=new ArrayList<Site>();
        var used=new HashSet<Cell>();
        var primary=new HashSet<Cell>();
        for(var l:plan.lots().values())
            if(l.place()!=Place.HOUSING&&l.place()!=Place.SHOPHOUSE)primary.add(l.cell());
        var cache=new HashMap<String,VillageCapitalBlueprints.Blueprint>();
        var modules=new EnumMap<Place,Integer>(Place.class);
        var sorted=plan.lots().values().stream().sorted(Comparator.<Lot>comparingInt(l->switch(l.place()){
            case MARKET,TOWN_HALL,FARM->0;
            case HOUSING,SHOPHOUSE->2;
            default->1;
        }).thenComparing(Lot::cell)).toList();
        for(var lot:sorted){
            var land=lot.cell();
            if(used.contains(land))continue;
            if(lot.place()==Place.PUBLIC_COURT){
                if(survey.get(land).use()!=Use.VACANT)throw new IllegalStateException("court no longer vacant");
                used.add(land);jobs.add(new Site(lot.place(),land,Set.of(land),lot.facing(),null));
                modules.merge(lot.place(),1,Integer::sum);continue;
            }
            var type=switch(lot.place()){
                case HOUSING->VillageCapitalBlueprints.Type.HOUSE;
                case SHOPHOUSE->VillageCapitalBlueprints.Type.SHOP;
                default->VillageCapitalBlueprints.Type.valueOf(lot.place().name());
            };
            var origins=new ArrayList<Cell>();origins.add(land);
            if(lot.place()==Place.FARM||lot.place()==Place.MARKET||lot.place()==Place.TOWN_HALL){
                int limit=lot.place()==Place.FARM?6:4;
                survey.keySet().stream().filter(c->!c.equals(land)&&!primary.contains(c)&&!plan.roads().containsKey(c)
                     && distance(c,land)<=limit).sorted(Comparator.comparingInt((Cell c)->distance(c,land)).thenComparing(Cell::compareTo))
                     .forEach(origins::add);
            }
            Site found=null;
            for(var origin:origins){
                found=select(lot,type,origin,plan,survey,used,primary,cache);
                if(found!=null)break;
            }
            if(found==null){
                if(lot.place()==Place.HOUSING||lot.place()==Place.SHOPHOUSE)continue;
                throw new IllegalStateException("No safe street-facing footprint for "+lot.place()+" at "+land);
            }
            used.addAll(found.parcels());jobs.add(found);modules.merge(lot.place(),1,Integer::sum);
        }
        if(!modules.keySet().containsAll(requiredPlaces()))throw new IllegalStateException("Missing building categories: "+
            requiredPlaces().stream().filter(k->!modules.containsKey(k)).toList());
        if(modules.getOrDefault(Place.HOUSING,0)*100<plan.surveyedUsable()*16)
            throw new IllegalStateException("Insufficient housing after civic plots were reserved");
        return List.copyOf(jobs);
    }
    private static int distance(Cell a,Cell b){return Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z());}
    private static Site select(Lot lot,VillageCapitalBlueprints.Type type,Cell land,
          Plan plan,Map<Cell,Survey> survey,Set<Cell> used,Set<Cell> primary,Map<String,VillageCapitalBlueprints.Blueprint> cache){
        if(used.contains(land)||plan.roads().containsKey(land))return null;
        var row=survey.get(land);
        if(row==null||row.use()!=Use.VACANT)return null;
        var faces=new ArrayList<>(List.of(Side.values()));faces.remove(lot.facing());faces.addFirst(lot.facing());
        for(var facing:faces){
            var street=plan.roads().get(land.move(facing));
            if(street==null||!row.ports().contains(facing)||street.floorY()!=row.floorY()||
               !survey.get(street.cell()).ports().contains(facing.opposite()))continue;
            var b=cache.computeIfAbsent(type.name()+"_"+facing.name(),
                k->VillageCapitalBlueprints.build(type,VillageCapitalBlueprints.Facing.valueOf(facing.name())));
            var e=b.entrances().getFirst().approach();
            var base=new Cell(land.x()-Math.floorDiv(e.x(),16),land.z()-Math.floorDiv(e.z(),16));
            var plots=new LinkedHashSet<Cell>();
            boolean ok=true;
            for(int x=0;x<b.width()/16;x++)for(int z=0;z<b.depth()/16;z++){
                var c=new Cell(base.x()+x,base.z()+z);var t=survey.get(c);
                if(used.contains(c)||t==null||t.use()!=Use.VACANT||t.floorY()!=row.floorY()||plan.roads().containsKey(c)
                    ||(!c.equals(land)&&primary.contains(c))){ok=false;break;}
                plots.add(c);
            }
            if(!ok)continue;
            for(var access:b.entrances()){
                var a=access.approach();
                var c=new Cell(base.x()+Math.floorDiv(a.x(),16),base.z()+Math.floorDiv(a.z(),16));
                var adj=plan.roads().get(c.move(facing));
                if(adj==null||!survey.get(c).ports().contains(facing)||adj.floorY()!=row.floorY()||
                  !survey.get(adj.cell()).ports().contains(facing.opposite())){ok=false;break;}
            }
            if(ok)return new Site(lot.place(),base,Set.copyOf(plots),facing,b);
        }
        return null;
    }
}

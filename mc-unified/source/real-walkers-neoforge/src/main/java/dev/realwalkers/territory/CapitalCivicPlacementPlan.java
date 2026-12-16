package dev.realwalkers.territory;

import java.util.*;
import java.util.function.Predicate;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** Choose civic focal points by real plots and street frontages, not fixed world coordinates. */
public final class CapitalCivicPlacementPlan {
    private CapitalCivicPlacementPlan(){}
    public enum Use { CLOCKTOWER, CHURCH, GOLDEN_WHEAT, TALL_HOUSE }
    public record Plot(int x,int z){
        public Plot step(Facing f){return switch(f){
            case NORTH->new Plot(x,z-1);case EAST->new Plot(x+1,z);
            case SOUTH->new Plot(x,z+1);case WEST->new Plot(x-1,z);};}
    }
    public record Placement(Use use,Plot anchor,Facing face,Blueprint building,Set<Plot> footprint,Set<Plot> front){
        public Placement{footprint=Set.copyOf(footprint);front=Set.copyOf(front);}
    }
    public record Layout(List<Placement> placements,List<Use> pending){
        public Layout{placements=List.copyOf(placements);pending=List.copyOf(pending);}
    }
    public static Layout choose(long seed, Plot publicSquare, Set<Plot> open, Set<Plot> connectedStreet,
                                Set<Plot> reserved, Predicate<Placement> nativePreflight){
        var kept=new HashSet<>(reserved);kept.add(publicSquare);
        var result=new ArrayList<Placement>();var pending=new ArrayList<Use>();
        var frontage=new HashSet<Plot>();
        for(var use:Use.values()){
            var choices=new ArrayList<Placement>();
            var variants=new EnumMap<Facing,Blueprint[]>(Facing.class);
            for(var f:Facing.values())variants.put(f,new Blueprint[]{building(use,f,0),use==Use.TALL_HOUSE?building(use,f,1):use==Use.CHURCH?CapitalCarriageLandmarks.compactGothicChurch(f):null});
            for(var at:open)for(var face:Facing.values()){
                if(kept.contains(at)||frontage.contains(at)||connectedStreet.contains(at))continue;
                var menus=variants.get(face);
                var forms=use==Use.CHURCH?List.of(menus[0],menus[1]):
                    List.of(menus[use==Use.TALL_HOUSE?(int)(stir(seed,at)&1):0]);
                for(var b:forms){
                var footprint=new HashSet<Plot>();var front=new HashSet<Plot>();boolean valid=true;
                for(int x=0;x<(b.width()+15)/16;x++)for(int z=0;z<(b.depth()+15)/16;z++){
                    var p=new Plot(at.x+x,at.z+z);
                    if(!open.contains(p)||kept.contains(p)||frontage.contains(p)||connectedStreet.contains(p))valid=false;
                    footprint.add(p);
                }
                if(!valid)continue;
                for(var entry:b.entrances()){
                    var edge=entry.approach();var own=new Plot(at.x+edge.x()/16,at.z+edge.z()/16);
                    var street=own.step(entry.facing());
                    if(!connectedStreet.contains(street)||kept.contains(street)&&!street.equals(publicSquare)){valid=false;break;}
                    front.add(street);
                }
                if(valid&&!front.isEmpty())choices.add(new Placement(use,at,face,b,footprint,front));
                }
            }
            choices.sort(Comparator.comparingInt((Placement p)->cost(p,publicSquare,result))
                .thenComparingLong(p->stir(seed,p.anchor)).thenComparingInt(p->p.face.ordinal()));
            var found=choices.stream().filter(nativePreflight).findFirst();
            if(found.isPresent()){
                var p=found.get();kept.addAll(p.footprint);frontage.addAll(p.front);result.add(p);
            }else pending.add(use);
        }
        return new Layout(result,pending);
    }
    private static long stir(long seed,Plot at){
        long l=seed^at.x*0xD1342543DE82EF95L^at.z*0xBF58476D1CE4E5B9L;
        l=(l^(l>>>30))*0xBF58476D1CE4E5B9L;return (l^(l>>>27))*0x94D049BB133111EBL;
    }
    private static int distance(Plot a,Plot b){return Math.abs(a.x-b.x)+Math.abs(a.z-b.z);}
    private static int cost(Placement p,Plot square,List<Placement> existing){
        int distance=distance(p.anchor,square);
        int rank=switch(p.use){
            case CLOCKTOWER->distance*8;
            case CHURCH->Math.abs(distance-4)*6+(p.footprint.size()==1?25:0);
            case GOLDEN_WHEAT->Math.abs(distance-2)*6;
            case TALL_HOUSE->Math.abs(distance-6)*5;
        };
        if(p.front.contains(square)&&p.use==Use.CLOCKTOWER)rank-=18;
        for(var e:existing)if(distance(p.anchor,e.anchor)<2)rank+=18;
        return rank;
    }
    private static Blueprint building(Use u,Facing f,long seed){return switch(u){
        case CLOCKTOWER->CapitalCarriageLandmarks.build(CapitalCarriageLandmarks.Kind.CLOCKTOWER,f);
        case CHURCH->CapitalCarriageLandmarks.build(CapitalCarriageLandmarks.Kind.CHURCH,f);
        case GOLDEN_WHEAT->CapitalCarriageLandmarks.goldenWheat(f);
        case TALL_HOUSE->CapitalCarriageLandmarks.tallHouse(f,seed);
    };}
}

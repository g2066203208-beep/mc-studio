package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Select authentic public greens and working yards from spare frontages; never occupy a built parcel. */
public final class CapitalGardenCourts {
    private CapitalGardenCourts(){}
    public enum Kind{POCKET_SQUARE, ORCHARD_GARDEN, PADDOCK}
    public record Park(Cell land,Side facing,Kind kind){}
    public static List<Park> plan(Map<Cell,Survey> rows,Plan draft,Set<Cell> structures,Cell hub,Cell farm,long seed){
        var free=new TreeMap<Cell,Side>();
        for(var r:rows.values()){
            var c=r.cell();
            if(r.use()!=Use.VACANT||structures.contains(c)||draft.roads().containsKey(c))continue;
            for(var d:Side.values())if(draft.roads().containsKey(c.move(d))&&CapitalOrganicStreets.seam(rows,c,d)){
                free.put(c,d);break;
            }
        }
        var out=new ArrayList<Park>();
        Comparator<Cell> tie=Comparator.comparingLong(c->CapitalOrganicStreets.noise(seed,c));
        if(farm!=null)free.keySet().stream().filter(c->CapitalOrganicStreets.distance(c,farm)<=4)
            .min(Comparator.comparingInt((Cell c)->CapitalOrganicStreets.distance(c,farm)).thenComparing(tie))
            .ifPresent(c->out.add(new Park(c,free.remove(c),Kind.PADDOCK)));
        for(int i=0;i<3;i++){
            int n=i;
            var c=free.keySet().stream().filter(p->out.stream().allMatch(q->CapitalOrganicStreets.distance(p,q.land())>=4))
                .min(Comparator.comparingInt((Cell p)->Math.abs(CapitalOrganicStreets.distance(p,hub)-(n==0?3:n==1?7:10))*5
                   +out.stream().mapToInt(q->Math.max(0,7-CapitalOrganicStreets.distance(p,q.land()))).sum()).thenComparing(tie));
            c.ifPresent(p->out.add(new Park(p,free.remove(p),n==0?Kind.POCKET_SQUARE:Kind.ORCHARD_GARDEN)));
        }
        return List.copyOf(out);
    }
}

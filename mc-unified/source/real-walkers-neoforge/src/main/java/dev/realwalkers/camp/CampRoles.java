package dev.realwalkers.camp;

import java.util.*;

/** Stable roles for a camp group, independent of weapons, combat AI and inventories. */
public final class CampRoles {
    public enum Duty { FIRE, COOK, GUARD, SUPPLIES, SERVE }
    private CampRoles(){}
    public static List<Set<Duty>> assign(int partySize){
        if(partySize<1)throw new IllegalArgumentException("camp must have at least one traveler");
        if(partySize==1)return List.of(Set.copyOf(EnumSet.allOf(Duty.class)));
        var duties=new ArrayList<EnumSet<Duty>>();
        for(int i=0;i<partySize;i++)duties.add(EnumSet.noneOf(Duty.class));
        duties.get(0).add(Duty.FIRE);
        duties.get(1).add(Duty.COOK);
        duties.get(partySize>=3?2:0).add(Duty.GUARD);
        duties.get(partySize>=4?3:1).add(Duty.SUPPLIES);
        duties.get(partySize>=5?4:1).add(Duty.SERVE);
        for(int i=5;i<partySize;i++)duties.get(i).add((i&1)==1?Duty.GUARD:Duty.SUPPLIES);
        return duties.stream().map(Set::copyOf).toList();
    }
}

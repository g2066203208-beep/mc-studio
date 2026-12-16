package dev.realwalkers;

import java.util.*;

/** Gate-front coordinates increase away from the opening, separately on each side. */
final class GateLaneQueue {
    private GateLaneQueue(){}
    record Entry(UUID id,long order,double front,double forward,double rear,double halfWidth){}
    record Slot(UUID id,double front,double lateral,boolean fits){}
    static List<Entry> fifo(Collection<Entry> intake){
        return intake.stream().sorted(Comparator.comparingLong(Entry::order).thenComparing(Entry::id)).toList();
    }
    static List<Slot> waiting(List<Entry> ordered,double headStation,double inner,double outer,double end){
        if(ordered.size()<2)return List.of();
        var out=new ArrayList<Slot>();
        Entry lead=ordered.getFirst();
        double rear=Math.max(lead.front,headStation)+lead.rear;
        for(var tail:ordered.subList(1,ordered.size())){
            double target=rear+tail.forward+2.0;
            double lateral=Math.max(inner+tail.halfWidth, (inner+outer)*.5);
            boolean fits=lateral+tail.halfWidth<=outer && target+tail.rear<=end;
            out.add(new Slot(tail.id,target,lateral,fits));
            rear=Math.max(tail.front, target)+tail.rear;
        }
        return List.copyOf(out);
    }
}

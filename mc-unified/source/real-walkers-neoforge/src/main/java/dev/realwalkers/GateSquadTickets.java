package dev.realwalkers;

import java.util.*;
import java.util.function.Predicate;

/** Shared same-lane arrival ticket, sealed before inspection starts. */
final class GateSquadTickets<L> {
    private final Map<L,Map<String,List<Ticket>>> lanes=new HashMap<>();
    static final class Ticket {
        final long order;
        final String squad;
        final Set<UUID> members=new LinkedHashSet<>();
        boolean sealed;
        Ticket(long order,String squad){this.order=order;this.squad=squad;}
    }
    Ticket enter(L lane,String squad,long order,UUID actor,Predicate<UUID> nearby){
        if(squad.isBlank())return null;
        var queue=lanes.computeIfAbsent(lane,k->new HashMap<>()).computeIfAbsent(squad,k->new ArrayList<>());
        for(var t:queue){
            if(t.members.contains(actor))return t;
            if(!t.sealed&&t.members.size()<6&&t.members.stream().allMatch(nearby)){t.members.add(actor);return t;}
        }
        var t=new Ticket(order,squad);t.members.add(actor);queue.add(t);return t;
    }
    void leave(L lane,Ticket t,UUID actor){
        if(t==null)return;
        t.members.remove(actor);
        if(!t.members.isEmpty())return;
        var groups=lanes.get(lane);if(groups==null)return;
        var queue=groups.get(t.squad);if(queue==null)return;
        queue.remove(t);if(queue.isEmpty())groups.remove(t.squad);if(groups.isEmpty())lanes.remove(lane);
    }
    void clear(){lanes.clear();}
}

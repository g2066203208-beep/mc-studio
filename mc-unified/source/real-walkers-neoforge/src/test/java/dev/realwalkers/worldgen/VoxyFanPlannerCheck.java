package dev.realwalkers.worldgen;
import java.util.HashSet;
import java.util.List;

public final class VoxyFanPlannerCheck {
    private static void check(boolean ok,String reason) {if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args) {
        var north=VoxyFanPlanner.plan(6,25,VoxyFanPlanner.heading(179));
        check(north.size()>450,"wide field, not three columns");
        check(north.contains(new VoxyFanPlanner.Target(-8,-14))&&north.contains(new VoxyFanPlanner.Target(8,-14)),"both sides");
        check(north.contains(new VoxyFanPlanner.Target(0,-25)),"far center");
        check(new HashSet<>(north).size()==north.size(),"no duplicates");
        int previous=0;
        for (var p:north) {
            int squared=p.x()*p.x()+p.z()*p.z();
            check(squared>=previous&&squared<=625,"near-first and radius");
            check(Math.max(Math.abs(p.x()),Math.abs(p.z()))>6&&p.z()<0,"outside vanilla and in front");
            previous=squared;
        }
        for(int i=0;i<16;i++)check(!VoxyFanPlanner.plan(6,25,i).isEmpty(),"all headings");
        try{VoxyFanPlanner.plan(6,99,0);throw new AssertionError("unbounded plan accepted");}catch(IllegalArgumentException expected){}
        System.out.println("Voxy fan planner passed: "+north.size()+" north targets within a 25-chunk radius");
    }
}

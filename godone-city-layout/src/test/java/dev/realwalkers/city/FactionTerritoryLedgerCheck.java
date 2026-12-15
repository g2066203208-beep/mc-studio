package dev.realwalkers.city;
import static dev.realwalkers.city.FactionTerritoryLedger.*;
public class FactionTerritoryLedgerCheck {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static void refuse(Runnable f){try{f.run();}catch(IllegalArgumentException e){return;}throw new AssertionError();}
    public static void main(String...args){
        var style=new Style("minecraft:diamond","SOUTH",32);
        var begin=FactionTerritoryLedger.empty().register("random_faction",style).register("another_side",style);
        var p=new CityPlanner.Point(-1,0);var q=new CityPlanner.Point(0,0);var next=new CityPlanner.Point(1,0);
        var a=begin.mutate("random_faction",p,true);
        var b=a.mutate("random_faction",q,true);
        var c=b.mutate("random_faction",next,true);
        ok(begin.boundaries().isEmpty()&&a.boundaries().getFirst().edges().size()==4);
        ok(b.boundaries().getFirst().edges().size()==6&&c.boundaries().getFirst().edges().size()==8);
        refuse(()->c.mutate("random_faction",q,false)); // disconnection rejected atomically
        refuse(()->c.mutate("another_side",q,true)); // exclusive ownership
        var reversed=c.mutate("random_faction",next,false);
        ok(reversed.owner(1,0)==null&&reversed.boundaries().equals(b.boundaries()));
        ok(new FactionTerritoryLedger(reversed.entries()).boundaries().equals(reversed.boundaries()));
        System.out.println("PASS generic registration and cross-coordinate claim/revoke, recomputed edge counts 4->6->8->6, overlap and disconnection fail closed");
    }
}

package dev.realwalkers.worldgen;
import dev.realwalkers.territory.TerritoryHundredPlan;
public final class MarketQuarterCheck {
    public static void main(String[] args){
        int n=0, fallback=0;
        for(int k=0;k<10;k++){
            long seed=k==0?177361:k*9181L;
            var cities=TerritoryHundredPlan.make(seed,-15,-15,t->false);
            for(int f=0;f<cities.size();f++){
                var c=cities.get(f);var p=OldTownRoadPlan.forClaim(c,seed,f,true,true,true,true);
                var s=p.market;
                if(s==null){fallback++;continue;}
                int roads=0;
                for(int x=s.x();x<s.x()+s.size();x++)for(int z=s.z();z<s.z()+s.size();z++){
                    if(!c.owns(x,z)||p.road(x,z)||p.hall!=null&&p.hall.owns(x,z)||
                        p.chapel!=null&&p.chapel.owns(x,z)||p.precinct!=null&&p.precinct.owns(x,z))
                        throw new AssertionError("Market overlap: "+c.id());
                    if(s.portChunk(x,z)&&p.road(x+s.dx(),z+s.dz()))roads++;
                }
                if(roads!=1)throw new AssertionError("Disconnected market "+c.id());
                if(k==0&&f==0)System.out.println("SPRING_MARKET "+s+" shops="+2*MarketQuarter.units(s));
                n++;
            }
        }
        System.out.println("MARKET_SITE_PASS sites="+n+" localFallback="+fallback);
        if(fallback!=0)throw new AssertionError("Missing full market in coverage sample");
    }
}

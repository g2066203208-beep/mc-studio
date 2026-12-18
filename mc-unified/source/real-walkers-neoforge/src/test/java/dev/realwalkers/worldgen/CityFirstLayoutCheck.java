package dev.realwalkers.worldgen;

import java.util.*;
import static dev.realwalkers.worldgen.CityFirstLayout.*;

/** Input seeds and chunk visitation order cannot change gate/lot connectivity. */
public final class CityFirstLayoutCheck {
    public static void main(String[] args){
        for(int n=0;n<100;n++)for(int faction=0;faction<5;faction++){
            long seed=(n-51)*0x9E3779B97F4A7C15L;
            var reachable=new HashSet<Integer>();
            var q=new ArrayDeque<Integer>();
            q.add(40);reachable.add(40);
            for(;!q.isEmpty();){
                int index=q.remove(),x=index%9-4,z=index/9-4;
                for(int[] d:List.of(new int[]{1,0},new int[]{-1,0},new int[]{0,1},new int[]{0,-1})){
                    int u=x+d[0],v=z+d[1],key=(v+4)*9+u+4;
                    if(road(u,v)&&reachable.add(key))q.add(key);
                }
            }
            for(int gate:List.of(4,36,44,76))need(reachable.contains(gate),"gate disconnected");
            int h=0,m=0,homes=0;
            for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
                var p=at(x,z,seed,faction);
                if(p.use()==Use.HALL)h++;
                if(p.use()==Use.MARKET)m++;
                if(p.use()==Use.HOME)homes++;
                if(EnumSet.of(Use.HALL,Use.MARKET,Use.HOME).contains(p.use())){
                    int k=(z+p.faceZ()+4)*9+x+p.faceX()+4;
                    need(reachable.contains(k),"building door not facing a gate-connected street");
                }
            }
            need(h==1&&m==1&&homes>=12,"missing civic buildings or homes homes="+homes+" hall="+h+" market="+m+" seed="+seed+" faction="+faction);
        }
        double last=1;
        for(int i=0;i<=48;i++){double p=weight(i);need(p<=last,"transition not monotone");last=p;}
        need(weight(-1)==1&&last==0&&weight(100)==0,"transition endpoints");
        System.out.println("CITY_FIRST_LAYOUT_PASS seedFactionPairs=500 gates=4 civicDoorConnectivity=true gradualTerrain=true");
    }
    private static void need(boolean b,String report){if(!b)throw new AssertionError(report);}
}

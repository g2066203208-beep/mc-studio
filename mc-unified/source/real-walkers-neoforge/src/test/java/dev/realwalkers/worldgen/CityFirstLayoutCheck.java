package dev.realwalkers.worldgen;

import java.util.*;
import static dev.realwalkers.worldgen.CityFirstLayout.*;

/** Input seeds and chunk visitation order cannot change gate/lot connectivity. */
public final class CityFirstLayoutCheck {
    public static void main(String[] args){
        for(int n=0;n<100;n++){
            long seed=(n-51)*0x9E3779B97F4A7C15L;
            var atlas=dev.realwalkers.territory.TerritoryHundredPlan.make(seed,-15,-15,key->false);
            var pads=new HashSet<Long>();
            need(atlas.size()==100,"missing towns");
            for(var claim:atlas)for(int dz=-9;dz<=9;dz++)for(int dx=-9;dx<=9;dx++){
                int x=(claim.centerX()>>4)+dx,z=(claim.centerZ()>>4)+dz;
                need(claim.owns(x,z),"town footprint exceeds claim");
                need(pads.add(dev.realwalkers.territory.ChunkTerritoryIndex.key(x,z)),"overlapping town plans");
            }
        }
        need(java.util.stream.IntStream.range(0,5).mapToObj(CityFirstLayout::profile).distinct().count()==5,
            "missing faction profile");
        for(int n=0;n<100;n++)for(int faction=0;faction<100;faction++){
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
        for(int run=1;run<=APPROACH_LENGTH;run++){
            for(int lateral=-8;lateral<=8;lateral++){
                int axis=7+lateral;
                for(int[] point:new int[][]{{EDGE_LOW-run,axis},{EDGE_HIGH+run,axis},{axis,EDGE_LOW-run},{axis,EDGE_HIGH+run}}){
                    need(pavedApproach(point[0],point[1])==(Math.abs(lateral)<=5),"approach width or alignment");
                    if(Math.abs(lateral)<=5)need(apronWeight(run,gateOffset(point[0],point[1]))==1,"paved profile shifted by terrain blend");
                    need(apronChunk(point[0]>>4,point[1]>>4,1),"approach missing feature protection");
                }
            }
        }
        need(!pavedApproach(7,EDGE_HIGH+49)&&!pavedApproach(EDGE_LOW-1,EDGE_LOW-1),"road escaped planned extent");
        need(apronWeight(80,0)==0&&apronWeight(48,16)==0,"blend didn't return to outside terrain");
        for(int end=-64;end<=319;end++){
            int previous=75, lastStep=0;
            for(int run=1;run<=48;run++){
                int y=approachGrade(75,end,run);
                need(run>8||y==75,"gate threshold not level");
                need(Math.abs(y-previous)<=1&&Math.abs(y-75)<=10,"sudden approach grade");
                if(y!=previous){need(run-lastStep>=4,"maximum slope limited to one block per four");lastStep=run;}
                previous=y;
            }
        }
        System.out.println("CITY_FIRST_LAYOUT_PASS seedSettlementPairs=10000 claimsNoOverlap=true gates=4 civicDoorConnectivity=true gradualTerrain=true approachLength=48 approachWidth=11");
    }
    private static void need(boolean b,String report){if(!b)throw new AssertionError(report);}
}

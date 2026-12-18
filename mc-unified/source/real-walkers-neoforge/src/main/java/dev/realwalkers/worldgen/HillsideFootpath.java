package dev.realwalkers.worldgen;

import java.util.*;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;

/** Short foot trails from a graded street into a genuine dry garden slope. */
final class HillsideFootpath {
    private HillsideFootpath(){}
    record Step(int x,int z,int y){}
    @FunctionalInterface interface Height {int at(int x,int z);}
    static final int INVALID=Integer.MIN_VALUE;
    static List<Step> trace(int face,int y,int across,Height terrain){
        var queue=new ArrayDeque<Step>();var seen=new HashMap<Step,Step>();
        int x=face==WEST?0:face==EAST?15:across;
        int z=face==NORTH?0:face==SOUTH?15:across;
        int base=terrain.at(x,z);
        if(base==INVALID||Math.abs(base-y)>1)return List.of();
        var start=new Step(x,z,y);
        queue.add(start);seen.put(start,null);
        Step best=null;int bestCost=Integer.MIN_VALUE;
        while(!queue.isEmpty()){
            var s=queue.remove();
            int in=switch(face){case WEST->s.x;case EAST->15-s.x;case NORTH->s.z;default->15-s.z;};
            int lateral=(face&3)!=0?s.z:s.x;
            int dy=Math.abs(s.y-y);
            if(in>=9&&in<=13&&dy>=3&&dy<=7&&s.y==terrain.at(s.x,s.z)){
                int score=in*3+dy*2-Math.abs(lateral-across)*2;
                if(score>bestCost){best=s;bestCost=score;}
            }
            for(int d:new int[]{WEST,EAST,NORTH,SOUTH}){
                int nx=s.x+(d==WEST?-1:d==EAST?1:0),nz=s.z+(d==NORTH?-1:d==SOUTH?1:0);
                if(nx<0||nx>15||nz<0||nz>15)continue;
                int advance=switch(face){case WEST->nx;case EAST->15-nx;case NORTH->nz;default->15-nz;};
                if(advance<in||advance>13||(advance==0&&(nx!=x||nz!=z)))continue;
                int side=(face&3)!=0?nz:nx;
                if(side<3||side>12||Math.abs(side-across)>4)continue;
                int raw=terrain.at(nx,nz);
                if(raw==INVALID)continue;
                int next=Math.clamp(raw,s.y-1,s.y+1);
                if(Math.abs(raw-next)>1||Math.abs(next-y)>7)continue;
                var point=new Step(nx,nz,next);
                if(!seen.containsKey(point)){seen.put(point,s);queue.add(point);}
            }
        }
        if(best==null)return List.of();
        var path=new ArrayList<Step>();
        for(var s=best;s!=null;s=seen.get(s))path.add(s);
        Collections.reverse(path);
        var used=new HashSet<Integer>();
        if(path.stream().anyMatch(s->!used.add(s.z*16+s.x)))return List.of();
        return List.copyOf(path);
    }
}

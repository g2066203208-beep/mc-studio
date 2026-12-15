package dev.realwalkers.city;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/** Contiguous founding core. Only its exterior receives a wall; each column follows the surveyed ground. */
public final class InnerCityWall {
    private InnerCityWall() {}
    public record Ground(int y, boolean clear) {}
    public record Column(int x,int z,int y,boolean gate) {}
    public record Plan(int x,int z,int width,int depth,List<Column> rim) {
        public Plan { rim=List.copyOf(rim); }
    }
    public static Optional<Plan> plan(int cx,int cz,Predicate<CityPlanner.Point> territory,
            BiFunction<Integer,Integer,Ground> sample) {
        for(int[] size:new int[][]{{9,7},{7,6},{6,5},{5,4},{4,4},{4,3},{3,3}}) {
            Plan best=null; int bestScore=Integer.MAX_VALUE;
            for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++) {
                int tx0=(cx>>4)+dx-size[0]/2,tz0=(cz>>4)+dz-size[1]/2;
                int w=size[0]*16-2,h=size[1]*16-2,x=tx0*16+1,z=tz0*16+1;
                boolean inside=true;
                for(int tx=x>>4;tx<=((x+w-1)>>4);tx++)
                    for(int tz=z>>4;tz<=((z+h-1)>>4);tz++)
                        if(!territory.test(new CityPlanner.Point(tx,tz)))inside=false;
                if(!inside)continue;
                var ring=new ArrayList<Column>(); boolean ok=true;
                for(int k=0;k<2*w+2*h-4;k++) {
                    int a,b;
                    if(k<w){a=x+k;b=z;}
                    else if(k<w+h-1){a=x+w-1;b=z+k-w+1;}
                    else if(k<2*w+h-2){a=x+2*w+h-3-k;b=z+h-1;}
                    else{a=x;b=z+2*w+2*h-4-k;}
                    var g=sample.apply(a,b);
                    if(g==null||!g.clear()){ok=false;break;}
                    if(!ring.isEmpty()&&Math.abs(ring.getLast().y()-g.y())>2){ok=false;break;}
                    ring.add(new Column(a,b,g.y(),false));
                }
                if(!ok||Math.abs(ring.getFirst().y()-ring.getLast().y())>2)continue;
                int gate=-1, gateScore=Integer.MAX_VALUE;
                for(int j=0;j<ring.size();j++) {
                    var c=ring.get(j); int gx=c.x()-x,gz=c.z()-z;
                    if((gx==0||gx==w-1) ? gz<5||gz>h-6 : gz!=0&&gz!=h-1||gx<5||gx>w-6)continue;
                    int low=c.y(),high=c.y();
                    for(int a=j-2;a<=j+2;a++){low=Math.min(low,ring.get(a).y());high=Math.max(high,ring.get(a).y());}
                    if(high-low>1)continue;
                    int score=10*(high-low)+Math.abs(c.x()-cx)+Math.abs(c.z()-cz);
                    if(score<gateScore){gate=j;gateScore=score;}
                }
                if(gate<0)continue;
                int score=16*(Math.abs(dx)+Math.abs(dz))+gateScore;
                for(int a=1;a<ring.size();a++)score+=Math.abs(ring.get(a).y()-ring.get(a-1).y());
                if(score>=bestScore)continue;
                for(int a=gate-2;a<=gate+2;a++) {
                    var c=ring.get(a);ring.set(a,new Column(c.x(),c.z(),c.y(),true));
                }
                bestScore=score;best=new Plan(x,z,w,h,ring);
            }
            if(best!=null)return Optional.of(best);
        }
        return Optional.empty();
    }
}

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
        return flexible(cx,cz,territory,sample);
    }
    private record Node(CityPlanner.Point p,int cost,int guess) {}
    private static int distance(CityPlanner.Point a,CityPlanner.Point b){
        return Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z());
    }
    private static List<CityPlanner.Point> route(CityPlanner.Point begin,CityPlanner.Point end,
            Predicate<CityPlanner.Point> allowed,BiFunction<Integer,Integer,Ground> sample){
        var q=new PriorityQueue<Node>(Comparator.comparingInt(Node::guess).thenComparingInt(Node::cost)
            .thenComparingInt(n->n.p.x()).thenComparingInt(n->n.p.z()));
        var score=new HashMap<CityPlanner.Point,Integer>();
        var path=new HashMap<CityPlanner.Point,CityPlanner.Point>();
        var ground=sample.apply(begin.x(),begin.z());
        if(ground==null||!ground.clear())return List.of();
        q.add(new Node(begin,0,distance(begin,end)*10));score.put(begin,0);
        while(!q.isEmpty()){
            var at=q.remove();
            if(score.get(at.p)!=at.cost)continue;
            if(at.p.equals(end)){
                var out=new ArrayList<CityPlanner.Point>();
                for(var p=end;p!=null;p=path.get(p))out.add(p);
                Collections.reverse(out);
                return out;
            }
            int y=sample.apply(at.p.x(),at.p.z()).y();
            for(var dir:CityPlanner.Side.values()){
                var n=dir.from(at.p);
                if(!allowed.test(n))continue;
                var g=sample.apply(n.x(),n.z());
                if(g==null||!g.clear()||Math.abs(g.y()-y)>3)continue;
                int cost=at.cost+10+Math.abs(g.y()-y)*5;
                if(cost>=score.getOrDefault(n,Integer.MAX_VALUE))continue;
                score.put(n,cost);path.put(n,at.p);q.add(new Node(n,cost,cost+distance(n,end)*10));
            }
        }
        return List.of();
    }
    private static Optional<Plan> flexible(int cx,int cz,Predicate<CityPlanner.Point> territory,
            BiFunction<Integer,Integer,Ground> sample){
        for(int[] size:new int[][]{{9,7},{7,6},{6,5},{5,4},{4,4},{4,3},{3,3}}){
            for(int radius=0;radius<=4;radius++)for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++){
                if(Math.abs(dx)+Math.abs(dz)!=radius)continue;
                int ix=(cx>>4)+dx-size[0]/2,iz=(cz>>4)+dz-size[1]/2;
                int jx=ix+size[0]-1,jz=iz+size[1]-1;
                boolean ok=true;
                for(int u=ix;u<=jx;u++)for(int v=iz;v<=jz;v++)if(!territory.test(new CityPlanner.Point(u,v)))ok=false;
                if(!ok)continue;
                int x=ix*16+1,z=iz*16+1,ex=jx*16+14,ez=jz*16+14;
                for(int offset:new int[]{7,4,10,2,13}){
                    var corners=List.of(new CityPlanner.Point(ix*16+offset,iz*16+offset),
                        new CityPlanner.Point(jx*16+15-offset,iz*16+offset),
                        new CityPlanner.Point(jx*16+15-offset,jz*16+15-offset),
                        new CityPlanner.Point(ix*16+offset,jz*16+15-offset));
                    var trace=new ArrayList<CityPlanner.Point>();var occupied=new HashSet<CityPlanner.Point>();
                    for(int side=0;side<4;side++){
                        final int edge=side;
                        var a=corners.get(side);var b=corners.get((side+1)%4);
                        var part=route(a,b,p->p.x()>=x&&p.x()<=ex&&p.z()>=z&&p.z()<=ez&&
                            (p.equals(b)||!occupied.contains(p))&&switch(edge){
                                case 0->p.z()>>4==iz&&p.x()>=a.x()&&p.x()<=b.x();
                                case 1->p.x()>>4==jx&&p.z()>=a.z()&&p.z()<=b.z();
                                case 2->p.z()>>4==jz&&p.x()<=a.x()&&p.x()>=b.x();
                                default->p.x()>>4==ix&&p.z()<=a.z()&&p.z()>=b.z();
                            },sample);
                        if(part.size()<2)break;
                        for(int i=0;i<part.size()-1;i++){trace.add(part.get(i));occupied.add(part.get(i));}
                        if(side==3&&trace.size()==occupied.size()&&occupied.stream().allMatch(p->
                            Arrays.stream(CityPlanner.Side.values()).filter(d->occupied.contains(d.from(p))).count()==2)){
                            int gate=-1,best=Integer.MAX_VALUE;
                            for(int i=2;i<trace.size()-2;i++){
                                var m=trace.get(i);var left=trace.get(i-2);var right=trace.get(i+2);
                                if(!((m.x()==left.x()&&m.x()==right.x()&&Math.abs(left.z()-right.z())==4)||
                                    (m.z()==left.z()&&m.z()==right.z()&&Math.abs(left.x()-right.x())==4)))continue;
                                int high=Integer.MIN_VALUE,low=Integer.MAX_VALUE;
                                for(int k=i-2;k<=i+2;k++){var p=trace.get(k);int y=sample.apply(p.x(),p.z()).y();high=Math.max(high,y);low=Math.min(low,y);}
                                if(high-low>1)continue;
                                int cost=Math.abs(m.x()-cx)+Math.abs(m.z()-cz)+10*(high-low);
                                if(cost<best){gate=i;best=cost;}
                            }
                            if(gate<0)break;
                            var out=new ArrayList<Column>();
                            for(int i=0;i<trace.size();i++){var p=trace.get(i);out.add(new Column(p.x(),p.z(),sample.apply(p.x(),p.z()).y(),Math.abs(i-gate)<=2));}
                            return Optional.of(new Plan(x,z,ex-x+1,ez-z+1,out));
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }
}

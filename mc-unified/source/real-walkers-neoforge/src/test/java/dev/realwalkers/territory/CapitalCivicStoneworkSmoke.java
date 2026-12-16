package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;
import static dev.realwalkers.territory.CapitalCivicStonework.*;
public final class CapitalCivicStoneworkSmoke {
    private static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    private static Map<Pos,String> map(Blueprint b){Map<Pos,String> m=new HashMap<>();for(Cell c:b.cells())check(m.put(c.pos(),c.blockState())==null,"duplicate");return m;}
    public static void main(String[] args){
        int variations=0;
        for(var kind:Kind.values()){
            var n=build(kind,Facing.NORTH);
            var m=map(n);
            check(n.width()==7 && n.depth()==(kind==Kind.CIVIC_SENTINEL?7:4),"native footprint");
            check(n.height()==(kind==Kind.CIVIC_SENTINEL?13:8)&&n.entrances().isEmpty(),"height/access");
            for(var f:Facing.values()){
                var r=build(kind,f);var rm=map(r);variations++;
                check(r.width()==(f.ordinal()%2==0?n.width():n.depth())&&r.depth()==(f.ordinal()%2==0?n.depth():n.width()),"rotate bounds");
                check(m.size()==rm.size(),"lost cells");
                for(var before:m.entrySet()){
                    Pos p=before.getKey();Pos q=switch(f){
                        case NORTH->p;case EAST->new Pos(n.depth()-1-p.z(),p.y(),p.x());
                        case SOUTH->new Pos(n.width()-1-p.x(),p.y(),n.depth()-1-p.z());
                        case WEST->new Pos(p.z(),p.y(),n.width()-1-p.x());};
                    check(q.x()>=0&&q.x()<r.width()&&q.y()>=0&&q.y()<r.height()&&q.z()>=0&&q.z()<r.depth(),"out of lot");
                    String s=before.getValue();
                    check(s.startsWith("minecraft:")&&!s.equals("minecraft:air"),"non-native or destructive");
                    for(var of:Facing.values())if(s.contains("facing="+of.key())){
                        s=s.replace("facing="+of.key(),"facing="+of.rotate(f).key());break;
                    }
                    check(s.equals(rm.get(q)),"rotated property "+q);
                }
                // Every authored feature has a face connection back to the footprint.
                Set<Pos> grounded=new HashSet<>();ArrayDeque<Pos> queue=new ArrayDeque<>();
                rm.keySet().stream().filter(p->p.y()==0).forEach(p->{grounded.add(p);queue.add(p);});
                while(!queue.isEmpty()){
                    var p=queue.remove();
                    for(int[] u:new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}){
                        var q=new Pos(p.x()+u[0],p.y()+u[1],p.z()+u[2]);if(rm.containsKey(q)&&grounded.add(q))queue.add(q);
                    }
                }
                check(grounded.size()==rm.size(),"detached block "+kind+" "+f);
            }
            if(kind==Kind.CIVIC_SENTINEL){
                check("minecraft:polished_diorite".equals(m.get(new Pos(3,11,1))),"projecting nose");
                check(!m.containsKey(new Pos(3,3,3))&&m.containsKey(new Pos(2,3,3))&&m.containsKey(new Pos(4,3,3)),"separate boots");
                check("minecraft:fern".equals(m.get(new Pos(0,1,0)))&&"minecraft:coarse_dirt".equals(m.get(new Pos(0,0,0))),"soil detail");
            }else check(!m.containsKey(new Pos(2,4,0))&&m.containsKey(new Pos(4,4,0))&&m.keySet().stream().map(Pos::z).distinct().count()==4,"relief depth");
            System.out.println(kind+" "+n.width()+"x"+n.depth()+"x"+n.height()+" "+m.size()+" native blocks.");
        }
        System.out.println(variations+" rotated blueprints verified.");
    }
}

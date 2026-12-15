package dev.realwalkers.city;
import java.util.*;
import static dev.realwalkers.city.WallModules.*;
/** Self-contained module checks, no game dependency. */
public class WallModulesCheck {
    private static void ok(boolean t){if(!t)throw new AssertionError();}
    public static void main(String[] args){
        for(var kind:Kind.values()) {
            var plain=make(kind,0,false);
            for(int rot=0;rot<4;rot++)for(boolean mirror:new boolean[]{false,true}){
                var other=make(kind,rot,mirror);
                ok(other.blocks().size()==plain.blocks().size());
                var typeA=new EnumMap<Material,Integer>(Material.class);var typeB=new EnumMap<Material,Integer>(Material.class);
                plain.blocks().values().forEach(t->typeA.merge(t,1,Integer::sum));
                other.blocks().values().forEach(t->typeB.merge(t,1,Integer::sum));
                ok(typeA.equals(typeB));
                if(kind==Kind.ROAD_GATE||kind==Kind.WICKET||kind==Kind.ASSEMBLED){
                    int width=kind==Kind.WICKET?WICKET_WIDTH:ROAD_WIDTH;
                    int height=kind==Kind.WICKET?WICKET_HEIGHT:ROAD_HEIGHT;
                    for(int x=-width/2;x<=width/2;x++)for(int y=0;y<height;y++)for(int z=0;z<THICK;z++){
                        int zz=mirror?-z:z;
                        Pos p=switch(rot){
                            case 0->new Pos(x,y,zz);case 1->new Pos(-zz,y,x);case 2->new Pos(-x,y,-zz);default->new Pos(zz,y,-x);
                        };
                        ok(!other.blocks().containsKey(p));
                    }
                }
            }
        }
        for(var k:List.of(Kind.INNER_CORNER,Kind.OUTER_CORNER)){
            Set<Pos> remaining=new HashSet<>();
            for(var p:make(k,0,false).blocks().keySet())if(p.y()==0)remaining.add(p);
            var next=new ArrayDeque<Pos>();var first=remaining.iterator().next();next.add(first);remaining.remove(first);
            while(!next.isEmpty()){
                var p=next.removeFirst();
                for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1}}){
                    var n=new Pos(p.x()+d[0],0,p.z()+d[1]);
                    if(remaining.remove(n))next.add(n);
                }
            }
            ok(remaining.isEmpty());
        }
        ok(make(Kind.STRAIGHT,0,false).ports().getLast().equals(new Port(16,1,10,1,0)));
        ok(make(Kind.RISE,0,false).ports().getFirst().deckHalf()==10);
        ok(make(Kind.RISE,0,false).ports().getLast().deckHalf()==14);
        ok(make(Kind.FALL,0,false).ports().getFirst().deckHalf()==14);
        ok(make(Kind.FALL,0,false).ports().getLast().deckHalf()==10);
        System.out.println("PASS 112 rotated/mirrored module variants, corner connectivity, elevation sockets and unobstructed 7x5 + 1x3 portal volumes");
    }
}

package dev.realwalkers.city;

import java.util.*;
/** Native block-independent wall grammar: local X is an outward-facing wall's longitudinal axis. */
public final class WallModules {
    private WallModules(){}
    public enum Material { FOOT, CORE, TRIM, WALK, SLAB_LOWER, SLAB_UPPER, SUPPORT }
    public enum Kind { STRAIGHT, SHORT, INNER_CORNER, OUTER_CORNER, RISE, FALL, HIGH_STEP,
        ROAD_GATE, WICKET, BRIDGE_HEAD, END, BUTTRESS, TOWER, ASSEMBLED }
    public record Pos(int x,int y,int z) {}
    public record Port(int x,int z,int deckHalf,int dx,int dz) {}
    public record Module(Map<Pos,Material> blocks,List<Port> ports) {
        public Module { blocks=Collections.unmodifiableMap(new LinkedHashMap<>(blocks));ports=List.copyOf(ports); }
    }
    public static final int THICK=3, ROAD_WIDTH=7, ROAD_HEIGHT=5, WICKET_WIDTH=1,WICKET_HEIGHT=3;
    private static void at(Map<Pos,Material> m,int x,int y,int z,Material mat){m.put(new Pos(x,y,z),mat);}
    private static void rail(Map<Pos,Material> m,int x,int startZ,int deck){
        for(int dz=0;dz<THICK;dz++) {
            int z=startZ+dz;
            // Numeric height is deck nominal top. Slabs add half steps on real block faces.
            int top=Math.floorDiv(deck-1,2);
            for(int y=0;y<top;y++)at(m,x,y,z,y==0?Material.FOOT:Material.CORE);
            if((deck&1)==0)at(m,x,top,z,Material.WALK);
            else at(m,x,top,z,Material.SLAB_LOWER);
            if(dz==0&&(x&1)==0)at(m,x,top+1,z,Material.TRIM);
            if(dz==2)at(m,x,top+1,z,Material.SLAB_LOWER);
        }
    }
    private static void cross(Map<Pos,Material> m,int x,int z,int len,int turn,int deck){
        var row=new LinkedHashMap<Pos,Material>();
        for(int i=0;i<len;i++)rail(row,i,0,deck);
        for(var e:row.entrySet()){var p=e.getKey();at(m,x+turn*p.z(),p.y(),z+p.x(),e.getValue());}
    }
    private static void line(Map<Pos,Material> m,int a,int b,int z,int deck){for(int x=a;x<=b;x++)rail(m,x,z,deck);}
    private static void gate(Map<Pos,Material> m,int width,int clear){
        int k=width/2;
        for(int x=-7;x<=7;x++)for(int z=0;z<3;z++){
            if(Math.abs(x)<=k)for(int y=clear;y<=clear+1;y++)at(m,x,y,z,y==clear?Material.TRIM:Material.WALK);
            else{
                rail(m,x,0,(clear+2)*2);
                if(Math.abs(x)==k+1)for(int y=0;y<=clear+3;y++)
                    at(m,x,y,z,y==0?Material.FOOT:y>=clear?Material.TRIM:Material.CORE);
            }
        }
        // Slab roof beyond each face but never consumes clear portal volume.
        for(int x=-k-1;x<=k+1;x++){at(m,x,clear+2,-1,Material.SLAB_LOWER);at(m,x,clear+2,3,Material.SLAB_LOWER);}
    }
    public static Module make(Kind kind,int rotation,boolean mirror){
        var m=new LinkedHashMap<Pos,Material>();
        var ports=new ArrayList<Port>();
        switch(kind){
            case STRAIGHT, SHORT -> {
                int lo=kind==Kind.STRAIGHT?0:4,hi=kind==Kind.STRAIGHT?15:11;
                line(m,lo,hi,0,10);ports.add(new Port(lo-1,1,10,-1,0));ports.add(new Port(hi+1,1,10,1,0));
            }
            case INNER_CORNER, OUTER_CORNER -> {
                int s=kind==Kind.INNER_CORNER?1:-1;
                line(m,-5,2,-1,10);
                cross(m,0,s==1?2:-5,4,s,10);
                // Fill and trim the whole perpendicular join, not two rails touching at a point.
                for(int x=-2;x<=2;x++)for(int z=-1;z<=1;z++)for(int y=0;y<5;y++)
                    m.putIfAbsent(new Pos(x,y,z),y==0?Material.FOOT:y==4?Material.WALK:Material.CORE);
                if(s<0){for(int x=-2;x<=0;x++)for(int y=0;y<5;y++)m.putIfAbsent(
                    new Pos(x,y,-2),y==0?Material.FOOT:y==4?Material.WALK:Material.CORE);}
            }
            case RISE,FALL,HIGH_STEP -> {
                for(int x=0;x<16;x++){
                    int n=kind==Kind.FALL?15-x:x;
                    int delta=kind==Kind.HIGH_STEP?Math.max(0,Math.min(8,n-3)):Math.max(0,Math.min(4,n-4));
                    rail(m,x,0,10+delta);
                }
                int a=kind==Kind.FALL?14:10,b=kind==Kind.HIGH_STEP?18:kind==Kind.RISE?14:10;
                ports.add(new Port(-1,1,a,-1,0));ports.add(new Port(16,1,b,1,0));
            }
            case ROAD_GATE -> gate(m,ROAD_WIDTH,ROAD_HEIGHT);
            case WICKET -> gate(m,WICKET_WIDTH,WICKET_HEIGHT);
            case BRIDGE_HEAD -> {
                for(int x=-6;x<=6;x++)for(int z=0;z<3;z++){
                    at(m,x,4,z,Material.WALK);
                    if(z!=1)at(m,x,5,z,Material.SLAB_LOWER);
                    if(Math.abs(x)>=3)for(int y=0;y<4;y++)at(m,x,y,z,Material.SUPPORT);
                }
            }
            case END,BUTTRESS,TOWER -> {
                line(m,-6,6,0,10);
                int q=kind==Kind.END?5:0, reach=kind==Kind.TOWER?3:1;
                for(int x=q-reach;x<=q+reach;x++)for(int z=-2;z<=3;z++){
                    int h=kind==Kind.TOWER?9:kind==Kind.BUTTRESS?6-Math.max(0,-z):6;
                    for(int y=0;y<h;y++)
                        if(kind!=Kind.TOWER||y==0||y>=7||x==q-reach||x==q+reach||z==-2||z==3)
                            at(m,x,y,z,y==0?Material.FOOT:y>=h-2?Material.TRIM:Material.SUPPORT);
                }
            }
            case ASSEMBLED -> {
                gate(m,ROAD_WIDTH,ROAD_HEIGHT);
                line(m,-13,-8,0,14);line(m,8,13,0,14);
                // Interior walk access comes from the production half-block profile.
                for(int i=0;i<14;i++) {
                    int half=1+i;
                    int y=Math.floorDiv(half-1,2);
                    at(m,-13+i,y,3,(half&1)==1?Material.SLAB_LOWER:Material.WALK);
                    if(y>0)at(m,-13+i,y-1,3,Material.SUPPORT);
                }
                for(int side:new int[]{-1,1})for(int z=-2;z<=5;z++)for(int y=0;y<7;y++){
                    int x=side*13;
                    at(m,x,y,z,y==0?Material.FOOT:y==6?Material.TRIM:Material.CORE);
                }
                for(int x=-13;x<=13;x++)for(int z=-7;z<=7;z++)at(m,x,-1,z,Material.FOOT);
            }
        }
        var built=new LinkedHashMap<Pos,Material>();
        m.forEach((p,v)->{int[] q=orient(p.x(),p.z(),rotation,mirror);at(built,q[0],p.y(),q[1],v);});
        var sockets=ports.stream().map(p->{
            var c=orient(p.x(),p.z(),rotation,mirror);var d=orient(p.dx(),p.dz(),rotation,mirror);
            return new Port(c[0],c[1],p.deckHalf(),d[0],d[1]);}).toList();
        return new Module(built,sockets);
    }
    private static int[] orient(int x,int z,int rotation,boolean mirror){
        if(mirror)z=-z;
        return switch(rotation&3){case 0->new int[]{x,z};case 1->new int[]{-z,x};
            case 2->new int[]{-x,-z};default->new int[]{z,-x};};
    }
}

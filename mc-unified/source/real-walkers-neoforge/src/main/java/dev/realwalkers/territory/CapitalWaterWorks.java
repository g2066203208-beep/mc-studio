package dev.realwalkers.territory;

import java.util.*;

/** Pure native block blueprints. Local y=0 is feet at street grade, y=-1 paved slab surface. */
public final class CapitalWaterWorks {
    public enum Facing { NORTH,EAST,SOUTH,WEST }
    public enum Kind { CANAL,RIVER,POND,BRIDGED_RIVER,SQUARE }
    public record Pos(int x,int y,int z){}
    public record Port(Pos feet,Facing outward,int clearWidth){}
    public record Blueprint(Kind kind,int width,int depth,Map<Pos,String> blocks,List<Port> ports){
        public Blueprint{blocks=Collections.unmodifiableMap(new LinkedHashMap<>(blocks));ports=List.copyOf(ports);}
    }
    private static final String WET="minecraft:water[level=0]", STONE="minecraft:stone_bricks",
        BED="minecraft:packed_mud", AIR="minecraft:air", COPING="minecraft:polished_andesite";
    private static final int[][] CARDINALS={{0,-1},{1,0},{0,1},{-1,0}};
    private CapitalWaterWorks(){}
    public static Blueprint canal(int waterWidth,int waterLength,int waterDepth,Facing f){
        return water(Kind.CANAL, waterWidth,waterLength,waterDepth,0,0,f);
    }
    public static Blueprint river(int waterWidth,int waterLength,int waterDepth,int meander,Facing f){
        return water(Kind.RIVER,waterWidth,waterLength,waterDepth,meander,0,f);
    }
    public static Blueprint riverBridge(int waterWidth,int waterLength,int waterDepth,int meander,int deckClearWidth,Facing f){
        check(deckClearWidth,5,11,"deck width");
        if(deckClearWidth%2==0)throw new IllegalArgumentException("bridge width must be odd");
        if(waterLength<deckClearWidth+4)throw new IllegalArgumentException("river cannot fit bridge and end seals");
        return water(Kind.BRIDGED_RIVER,waterWidth,waterLength,waterDepth,meander,deckClearWidth,f);
    }
    public static Blueprint pond(int waterWidth,int waterLength,int waterDepth,Facing f){
        return water(Kind.POND,waterWidth,waterLength,waterDepth,0,0,f);
    }
    public static Blueprint square(int width,int length,int avenue,Facing f){
        check(width,9,64,"square width");check(length,9,64,"square length");check(avenue,5,11,"square entrances");
        if(avenue%2==0||avenue>Math.min(width,length)-2)throw new IllegalArgumentException("odd cart width must fit plaza");
        var m=new Builder(Kind.SQUARE,width,length);
        int mx=width/2,mz=length/2,r=avenue/2;
        for(int x=0;x<width;x++)for(int z=0;z<length;z++){
            boolean cross=Math.abs(x-mx)<=r||Math.abs(z-mz)<=r;
            boolean rim=x==0||x==width-1||z==0||z==length-1;
            m.put(x,-1,z,cross?STONE:rim?COPING:(x+z)%5==0?"minecraft:andesite":"minecraft:smooth_stone");
            for(int y=0;y<=3;y++)m.put(x,y,z,AIR);
        }
        m.ports.addAll(List.of(new Port(new Pos(mx,0,0),Facing.NORTH,avenue),new Port(new Pos(width-1,0,mz),Facing.EAST,avenue),
            new Port(new Pos(mx,0,length-1),Facing.SOUTH,avenue),new Port(new Pos(0,0,mz),Facing.WEST,avenue)));
        return m.finish(f);
    }
    private static Blueprint water(Kind k,int width,int length,int deep,int meander,int bridge,Facing f){
        check(width,k==Kind.POND?5:3,35,"wet width");
        check(length,k==Kind.POND?5:8,72,"wet length");
        check(deep,1,4,"water depth");check(meander,0,8,"meander");
        int outer=width+2*meander+6,zlen=length+4,top=-3,bed=top-deep;
        var m=new Builder(k,outer,zlen);
        var wet=new boolean[outer][zlen];
        for(int z=2;z<length+2;z++){
            double t=(z-2)/(double)(length-1);
            int offset=(int)Math.round(Math.sin(t*Math.PI*2)*meander),left=3+meander+offset;
            for(int x=left;x<left+width;x++){
                if(k==Kind.POND){
                    double u=(x-left-(width-1)/2.0)/(width*.5), v=(z-2-(length-1)/2.0)/(length*.5);
                    if(u*u+v*v>1)continue;
                }
                wet[x][z]=true;
            }
        }
        // Refuse discontinuous or overly steep per-row offsets; one block of drift per row max.
        if(k==Kind.RIVER||k==Kind.BRIDGED_RIVER)for(int z=3;z<length+2;z++){
            int old=first(wet,z-1),next=first(wet,z);
            if(Math.abs(old-next)>1)throw new IllegalArgumentException("increase river length or reduce meander");
        }
        for(int x=1;x<outer-1;x++)for(int z=1;z<zlen-1;z++){
            if(wet[x][z]){
                m.put(x,bed,z,k==Kind.CANAL?STONE:BED);
                for(int y=bed+1;y<=top;y++)m.put(x,y,z,WET);
                m.put(x,-2,z,AIR);m.put(x,-1,z,AIR);m.put(x,0,z,AIR);
            }else{
                boolean edge=false;
                for(var delta:CARDINALS)edge|=wet[x+delta[0]][z+delta[1]];
                if(!edge)continue;
                for(int y=bed;y<=-2;y++)m.put(x,y,z,k==Kind.CANAL?STONE:(x+z)%3==0?STONE:"minecraft:cobblestone");
                m.put(x,-1,z,k==Kind.CANAL?COPING:(x+z)%4==0?"minecraft:mossy_stone_bricks":STONE);
            }
        }
        if(bridge>0){
            int mid=zlen/2,r=bridge/2;
            for(int x=0;x<outer;x++)for(int z=mid-r-1;z<=mid+r+1;z++){
                boolean rail=z==mid-r-1||z==mid+r+1;
                m.put(x,-1,z,x%5==0?COPING:STONE);
                if(rail)m.put(x,0,z,STONE);
                else for(int y=0;y<=3;y++)m.put(x,y,z,AIR);
                if(!wet[x][z])for(int y=bed;y<=-2;y++)m.put(x,y,z,STONE);
            }
            m.ports.add(new Port(new Pos(0,0,mid),Facing.WEST,bridge));
            m.ports.add(new Port(new Pos(outer-1,0,mid),Facing.EAST,bridge));
        }
        return m.finish(f);
    }
    private static int first(boolean[][] wet,int z){for(int x=0;x<wet.length;x++)if(wet[x][z])return x;throw new IllegalArgumentException("empty channel");}
    private static void check(int i,int min,int max,String name){if(i<min||i>max)throw new IllegalArgumentException(name);}
    private static final class Builder {
        final Kind kind;final int w,d;
        final Map<Pos,String> cells=new LinkedHashMap<>();final List<Port> ports=new ArrayList<>();
        Builder(Kind kind,int w,int d){this.kind=kind;this.w=w;this.d=d;}
        void put(int x,int y,int z,String id){cells.put(new Pos(x,y,z),id);}
        Pos rotate(Pos p,Facing f){return switch(f){
            case NORTH->p;case EAST->new Pos(d-1-p.z,p.y,p.x);case SOUTH->new Pos(w-1-p.x,p.y,d-1-p.z);case WEST->new Pos(p.z,p.y,w-1-p.x);
        };}
        Blueprint finish(Facing f){
            var rotated=new LinkedHashMap<Pos,String>();cells.forEach((p,id)->rotated.put(rotate(p,f),id));
            return new Blueprint(kind,f.ordinal()%2==0?w:d,f.ordinal()%2==0?d:w,rotated,
                ports.stream().map(p->new Port(rotate(p.feet,f),Facing.values()[(p.outward.ordinal()+f.ordinal())%4],p.clearWidth)).toList());
        }
    }
}

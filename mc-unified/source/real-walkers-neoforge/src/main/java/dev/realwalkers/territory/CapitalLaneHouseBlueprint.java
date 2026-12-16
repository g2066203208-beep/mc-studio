package dev.realwalkers.territory;

import java.util.*;
import java.util.regex.Pattern;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** Narrow independently fronted houses for surplus verges. No external eaves, foundations or writes. */
public final class CapitalLaneHouseBlueprint {
    public enum Kind {
        SLIM_5X12(5,12), SHOP_6X10(6,10), CORNER_7X9(7,9), STREET_12X6(12,6);
        public final int width,depth;
        Kind(int width,int depth){this.width=width;this.depth=depth;}
    }
    private static final Pattern FACE=Pattern.compile("(?<=facing=)(north|east|south|west)");
    private record Style(String log,String wall,String stone,String timber,String roof){}
    private static final List<Style> STYLES=List.of(
        new Style("stripped_spruce_log","white_terracotta","cobblestone","spruce","dark_oak"),
        new Style("stripped_oak_log","mud_bricks","andesite","oak","brick"),
        new Style("stripped_dark_oak_log","yellow_terracotta","stone_bricks","dark_oak","spruce"),
        new Style("stripped_spruce_log","light_gray_terracotta","cobbled_deepslate","spruce","dark_prismarine"));
    private CapitalLaneHouseBlueprint(){}
    public static Blueprint build(Kind kind,Facing facing,long seed){
        var rng=new SplittableRandom(seed^((1L+kind.ordinal())*0x9e3779b97f4a7c15L));
        var s=STYLES.get(rng.nextInt(STYLES.size()));
        int stories=kind==Kind.CORNER_7X9||kind==Kind.STREET_12X6?3:kind==Kind.SLIM_5X12&&rng.nextInt(3)==0?3:2;
        int w=kind.width,d=kind.depth,back=d-1,mid=(w-1)/2,roofBase=4*stories;
        var b=new B(w,d);
        b.fill(0,0,1,w-1,0,back,s.timber+"_planks");
        for(int floor=1;floor<stories;floor++)b.fill(1,floor*4,2,w-2,floor*4,back-1,s.timber+"_planks");
        for(int y=1;y<=roofBase;y++)for(int x=0;x<w;x++)for(int z=1;z<=back;z++){
            boolean face=z==1||z==back, side=x==0||x==w-1;
            if(!face&&!side)continue;
            String block;
            if(y==1)block=s.stone;
            else if(face&&side||side&&z%4==1||face&&x==mid&&y%4!=2)block=s.log+"[axis=y]";
            else if(y%4==0)block=s.timber+"_planks";
            else if(face&&y%4==2&&Math.abs(x-mid)==1||side&&y%4==2&&z%4==0)block="glass";
            else block=s.wall;
            b.p(x,y,z,block);
        }
        String door=s.timber+"_door[facing=north,open=false,powered=false,hinge=left,half=";
        b.p(mid,0,0,s.stone);b.p(mid,1,0,"air");b.p(mid,2,0,"air");
        b.p(mid,1,1,door+"lower]");b.p(mid,2,1,door+"upper]");
        b.fill(mid,1,2,mid,2,3,"air");
        b.p(1,1,back-1,"barrel[facing=up]");
        b.p(1,1,back-2,kind==Kind.SHOP_6X10||kind==Kind.STREET_12X6?"lectern[facing=north]":"crafting_table");
        if(kind==Kind.SHOP_6X10||kind==Kind.STREET_12X6)for(int x=0;x<w;x++)b.p(x,3,0,x%2==0?"red_wool":"white_wool");
        if(kind==Kind.CORNER_7X9){b.p(1,1,0,"lantern");b.p(w-2,1,0,"lantern");}
        int bedY=(stories-1)*4+1;
        b.p(1,bedY,3,"red_bed[facing=south,part=foot,occupied=false]");
        b.p(1,bedY,4,"red_bed[facing=south,part=head,occupied=false]");
        b.p(w-2,bedY,back-1,"bookshelf");
        for(int floor=0;floor<stories-1;floor++)for(int i=0;i<4;i++){
            int x=floor%2==0?w-2:1,y=floor*4+1+i,z=floor%2==0?back-1-i:back-4+i;
            String dir=floor%2==0?"north":"south";
            b.p(x,y,z,s.timber+"_stairs[facing="+dir+",half=bottom,shape=straight]");
            b.p(x,y+1,z,"air");b.p(x,y+2,z,"air");
        }
        for(int x=0;x<w;x++){
            int step=Math.min(x,w-1-x), y=roofBase+1+step;
            for(int z=0;z<=back;z++){
                String roof=x==mid||w%2==0&&x==mid+1?s.timber+"_slab[type=bottom]":
                    s.roof+"_stairs[facing="+(x<mid?"east":"west")+",half=bottom,shape=straight]";
                b.p(x,y,z,roof);
            }
            if(step>0)for(int z:new int[]{1,back})b.fill(x,roofBase+1,z,x,y-1,z,s.wall);
        }
        b.p(mid,roofBase+1,1,"glass");
        int flue=w-2;
        for(int y=roofBase;y<=roofBase+5;y++)b.p(flue,y,back-2,"bricks");
        b.p(flue,roofBase+6,back-2,"brick_wall");
        return b.finish(facing,mid);
    }
    private static final class B {
        final int w,d;final Map<Pos,String> map=new HashMap<>();
        B(int w,int d){this.w=w;this.d=d;}
        void p(int x,int y,int z,String id){
            if(x<0||x>=w||z<0||z>=d||y<0)throw new IllegalArgumentException("outside strip building");
            map.put(new Pos(x,y,z),"minecraft:"+id);
        }
        void fill(int ax,int ay,int az,int bx,int by,int bz,String id){
            for(int x=ax;x<=bx;x++)for(int y=ay;y<=by;y++)for(int z=az;z<=bz;z++)p(x,y,z,id);
        }
        Pos rot(Pos p,Facing f){return switch(f){
            case NORTH->p;
            case EAST->new Pos(d-1-p.z(),p.y(),p.x());
            case SOUTH->new Pos(w-1-p.x(),p.y(),d-1-p.z());
            case WEST->new Pos(p.z(),p.y(),w-1-p.x());
        };}
        Blueprint finish(Facing f,int mid){
            var cells=map.entrySet().stream().map(e->new Cell(rot(e.getKey(),f),FACE.matcher(e.getValue()).replaceAll(
                x->Facing.valueOf(x.group().toUpperCase(Locale.ROOT)).rotate(f).key())))
                .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
            return new Blueprint(f.ordinal()%2==0?w:d,f.ordinal()%2==0?d:w,
                1+cells.stream().mapToInt(c->c.pos().y()).max().orElse(0),cells,
                List.of(new Entrance(rot(new Pos(mid,1,1),f),rot(new Pos(mid,1,0),f),f)));
        }
    }
}

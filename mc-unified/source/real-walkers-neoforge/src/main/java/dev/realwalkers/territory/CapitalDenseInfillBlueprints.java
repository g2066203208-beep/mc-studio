package dev.realwalkers.territory;

import java.util.*;
import java.util.regex.Pattern;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** Whole-chunk frontage modules; explicit two-house party walls or a through service alley. */
public final class CapitalDenseInfillBlueprints {
    public enum Variant { ROW_TWO, SHOP_ROW, SERVICE_PASSAGE }
    private record Palette(String frame,String infill,String base,String wood,String roof){}
    private static final Palette[] COLORS={
        new Palette("stripped_spruce_log","white_terracotta","cobblestone","spruce","dark_oak"),
        new Palette("stripped_dark_oak_log","mud_bricks","stone_bricks","dark_oak","spruce"),
        new Palette("stripped_oak_log","yellow_terracotta","cobbled_deepslate","oak","dark_oak"),
        new Palette("stripped_spruce_log","light_gray_terracotta","andesite","spruce","dark_prismarine")};
    private static final Pattern DIR=Pattern.compile("(?<=facing=)(north|east|south|west)");
    private CapitalDenseInfillBlueprints(){}
    public static Blueprint build(Variant variant,Facing facing,long seed){
        var rng=new SplittableRandom(seed^((1L+variant.ordinal())*0x9e3779b97f4a7c15L));
        var b=new Builder();int first=rng.nextInt(COLORS.length);
        var a=COLORS[first];var c=COLORS[(first+rng.nextInt(1,COLORS.length))%COLORS.length];
        int fa=variant==Variant.SHOP_ROW?3:2,fb=variant==Variant.ROW_TWO?3:fa-1;
        switch(variant){
            case ROW_TWO->{
                int split=rng.nextInt(7,9);
                b.house(0,split-1,1,rng.nextInt(12,15),fa,a,false);
                b.house(split,15,1,rng.nextInt(11,14),fb,c,false);
            }
            case SHOP_ROW->{
                int split=rng.nextInt(7,10);
                b.house(0,split-1,1,rng.nextInt(11,14),fa,a,true);
                b.house(split,15,1,rng.nextInt(12,15),fb,c,true);
            }
            case SERVICE_PASSAGE->{
                b.house(0,6,1,rng.nextInt(12,15),fa,a,false);
                b.house(9,15,2,rng.nextInt(11,14),fb,c,true);
                for(int z=0;z<16;z++)for(int x=7;x<=8;x++){
                    b.put(x,0,z,z%5==0?"cobblestone":"gravel");
                    b.put(x,1,z,"air");b.put(x,2,z,"air");
                }
            }
        }
        return b.finish(facing);
    }
    private static final class Builder {
        final Map<Pos,String> map=new HashMap<>();final List<Entrance> entrances=new ArrayList<>();
        void put(int x,int y,int z,String id){
            if(x<0||x>15||z<0||z>15||y<0)throw new IllegalArgumentException("out of lot");
            map.put(new Pos(x,y,z),"minecraft:"+id);
        }
        void fill(int ax,int ay,int az,int bx,int by,int bz,String id){
            for(int x=ax;x<=bx;x++)for(int y=ay;y<=by;y++)for(int z=az;z<=bz;z++)put(x,y,z,id);
        }
        void house(int x0,int x1,int z0,int z1,int floors,Palette p,boolean shop){
            int mid=(x0+x1)/2,top=4*floors;
            fill(x0,0,z0,x1,0,z1,p.wood+"_planks");
            for(int floor=1;floor<floors;floor++)fill(x0+1,floor*4,z0+1,x1-1,floor*4,z1-1,p.wood+"_planks");
            for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++)if(x==x0||x==x1||z==z0||z==z1)
                for(int y=1;y<=top;y++){
                    boolean front=z==z0||z==z1, beam=(x==x0||x==x1)&&(z==z0||z==z1)||front&&(x-x0)%3==0;
                    String s=y==1?p.base:beam?p.frame+"[axis=y]":y%4==0?p.wood+"_planks":
                         front&&y%4==2&&(Math.abs(mid-x)==2||shop&&y==2)?"glass":p.infill;
                    put(x,y,z,s);
                }
            String door=p.wood+"_door[facing=north,hinge=left,open=false,powered=false,half=";
            put(mid,1,z0,door+"lower]");put(mid,2,z0,door+"upper]");
            fill(mid,0,0,mid,0,z0,"stone_bricks");fill(mid,1,0,mid,2,z0-1,"air");
            fill(mid,1,z0+1,mid,2,z0+2,"air");
            entrances.add(new Entrance(new Pos(mid,1,z0),new Pos(mid,1,0),Facing.NORTH));
            put(mid-1,1,0,"lantern");
            if(shop){
                for(int n=-2;n<=2;n++)if(n!=0)put(mid+n,3,z0-1,n%2==0?"white_wool":"red_wool");
                put(x0+1,1,z0+3,"barrel[facing=up]");put(mid+1,1,z0+4,"lectern[facing=north]");
            }else put(x0+1,1,z0+4,"crafting_table");
            for(int floor=0;floor<floors-1;floor++){
                int x=floor%2==0?x1-2:x0+2;
                for(int n=0;n<4;n++){
                    int y=floor*4+1+n,z=z1-2-n;
                    put(x,y,z,p.wood+"_stairs[facing=north,half=bottom,shape=straight]");
                    put(x,y+1,z,"air");put(x,y+2,z,"air");
                }
            }
            int bed=4*(floors-1)+1;
            put(x0+1,bed,z1-3,"red_bed[facing=north,part=foot,occupied=false]");
            put(x0+1,bed,z1-4,"red_bed[facing=north,part=head,occupied=false]");
            for(int x=x0;x<=x1;x++){
                int rise=Math.min(x-x0,x1-x), y=top+1+rise;
                for(int z=z0-1;z<=z1;z++)put(x,y,z,x==mid?p.wood+"_slab[type=bottom]":
                    p.roof+"_stairs[facing="+(x<mid?"east":"west")+",half=bottom,shape=straight]");
                if(y>top+1){fill(x,top+1,z0,x,y-1,z0,p.infill);fill(x,top+1,z1,x,y-1,z1,p.infill);}
            }
            put(mid,top+1,z0,"glass");
            int flue=x1-1,flueZ=z1-2;
            for(int y=top;y<=top+4;y++)put(flue,y,flueZ,"bricks");
            put(flue,top+5,flueZ,"brick_wall");
            for(int z=z1+1;z<=15;z++)put(mid,0,z,"gravel");
            put(x0+1,1,15,"barrel[facing=up]");
        }
        Pos rot(Pos p,Facing f){return switch(f){
            case NORTH->p;case EAST->new Pos(15-p.z(),p.y(),p.x());
            case SOUTH->new Pos(15-p.x(),p.y(),15-p.z());case WEST->new Pos(p.z(),p.y(),15-p.x());
        };}
        Blueprint finish(Facing f){
            var out=map.entrySet().stream().map(e->new Cell(rot(e.getKey(),f),DIR.matcher(e.getValue()).replaceAll(m->
                Facing.valueOf(m.group().toUpperCase(Locale.ROOT)).rotate(f).key())))
                .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
            return new Blueprint(16,16,1+out.stream().mapToInt(c->c.pos().y()).max().orElse(0),out,
                entrances.stream().map(e->new Entrance(rot(e.lowerDoor(),f),rot(e.approach(),f),f)).toList());
        }
    }
}

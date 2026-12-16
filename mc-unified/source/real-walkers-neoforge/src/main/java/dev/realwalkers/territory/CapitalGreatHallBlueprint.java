package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** A dense 3-by-2 chunk medieval meeting hall: high nave, low aisles and unequal gate towers. */
public final class CapitalGreatHallBlueprint {
    private CapitalGreatHallBlueprint(){}
    private static final int W=48,D=32;
    public static Blueprint build(Facing facing){
        var g=new Hall();g.make();
        int width=facing.ordinal()%2==0?W:D, depth=facing.ordinal()%2==0?D:W;
        var cells=g.cells.entrySet().stream().map(e->new Cell(rot(e.getKey(),facing),state(e.getValue(),facing)))
            .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
        var entries=List.of(19,23,27).stream().map(x->new Entrance(rot(new Pos(x,1,5),facing),rot(new Pos(x,1,0),facing),facing)).toList();
        return new Blueprint(width,depth,1+cells.stream().mapToInt(c->c.pos().y()).max().orElse(0),cells,entries);
    }
    private static Pos rot(Pos p,Facing f){return switch(f){
        case NORTH->p;case EAST->new Pos(D-1-p.z(),p.y(),p.x());
        case SOUTH->new Pos(W-1-p.x(),p.y(),D-1-p.z());case WEST->new Pos(p.z(),p.y(),W-1-p.x());
    };}
    private static String state(String s,Facing f){
        for(var d:Facing.values())if(s.contains("facing="+d.key()))return s.replace("facing="+d.key(),"facing="+d.rotate(f).key());
        if(f.ordinal()%2!=0){
            if(s.contains("axis=x"))return s.replace("axis=x","axis=z");
            if(s.contains("axis=z"))return s.replace("axis=z","axis=x");
        }
        return s;
    }
    private static final class Hall{
        final Map<Pos,String> cells=new HashMap<>();
        void p(int x,int y,int z,String id){
            if(x<0||x>=W||z<0||z>=D||y<0)throw new IllegalArgumentException("outside great hall");
            cells.put(new Pos(x,y,z),"minecraft:"+id);
        }
        void f(int x,int y,int z,int X,int Y,int Z,String id){
            for(int i=x;i<=X;i++)for(int k=z;k<=Z;k++)for(int j=y;j<=Y;j++)p(i,j,k,id);
        }
        void make(){
            f(2,0,0,45,0,30,"polished_andesite");f(2,1,0,45,3,30,"air");
            f(5,1,5,42,12,28,"air");
            for(int x=5;x<=42;x++)for(int z=6;z<=27;z++)p(x,0,z,(x/2+z/2)%2==0?"polished_andesite":"smooth_sandstone");
            wall(5,5,42,28,7);
            // Clash-free clear nave and low canopy side aisles.
            for(int z=5;z<=28;z++){
                for(int x=5;x<=12;x++)p(x,7+(x-5)/3,z,"dark_prismarine_stairs[facing=east]");
                for(int x=35;x<=42;x++)p(x,7+(42-x)/3,z,"dark_prismarine_stairs[facing=west]");
                for(int x:new int[]{13,34})for(int y=8;y<=14;y++){
                    String id=(y==11||y==12)&&z%5>=1&&z%5<=3?"light_blue_stained_glass":y==14?"chiseled_stone_bricks":"smooth_sandstone";
                    p(x,y,z,id);
                }
            }
            // Tall pitched roof rises over the clerestory, with bronze-colored stone trim and end gables.
            for(int x=12;x<=35;x++){
                int r=Math.min(x-12,35-x);
                int y=15+Math.min(r,7);
                f(x,y,4,x,y,29,r>=7?"dark_prismarine_slab[type=top]":
                    "dark_prismarine_stairs[facing="+(x<24?"east":"west")+"]");
                if(x>=13&&x<=34){
                    f(x,8,5,x,y-1,5,"stone_bricks");
                    f(x,8,28,x,y-1,28,"stone_bricks");
                }
            }
            for(int z:new int[]{8,13,18,23,27}){
                bay(z);
                if(z<27){
                    buttress(3,5,z,true);
                    buttress(42,44,z,false);
                }
            }
            tower(3,3,11,11,20,true);
            tower(36,4,44,12,16,false);
            f(11,1,8,13,3,9,"air");f(34,1,9,36,3,10,"air");
            // Monumental street-facing portals with separate vaulted arch accents.
            for(int x:new int[]{19,23,27})portal(x);
            for(int x=21;x<=25;x++)for(int y=10;y<=15;y++){
                int r=Math.abs(x-23)+Math.abs(y-12);
                p(x,y,5,r<=3?"orange_stained_glass":"chiseled_stone_bricks");
            }
            // Dais and rows with a broad walk-through central aisle.
            f(17,1,24,30,1,27,"polished_andesite");
            f(21,1,23,26,1,23,"stone_brick_stairs[facing=south]");
            p(23,2,25,"lectern[facing=north,has_book=false,powered=false]");
            p(24,2,26,"bell[facing=north,attachment=floor,powered=false]");
            for(int z:new int[]{11,14,17,20})for(int x=15;x<=32;x++){
                if(x>=21&&x<=26)continue;
                p(x,1,z,"dark_oak_stairs[facing=south]");
            }
            for(int x=22;x<=25;x++)for(int z=6;z<=21;z++)p(x,0,z,"red_glazed_terracotta[facing=north]");
            for(int x:new int[]{8,38}){
                f(x,1,21,x+1,2,24,"bookshelf");
                p(x,1,17,"cartography_table");p(x,1,15,"barrel[facing=north,open=false]");
            }
            for(int x:new int[]{18,29}){
                p(x,1,1,"chiseled_stone_bricks");p(x,2,1,"lantern");
            }
        }
        void wall(int x,int z,int X,int Z,int h){
            for(int i=x;i<=X;i++)for(int k=z;k<=Z;k++)if(i==x||i==X||k==z||k==Z)
                for(int y=1;y<=h;y++){
                    int along=i==x||i==X?k:i;
                    String s=y==1?"cobbled_deepslate":y==h?"cut_sandstone":"stone_bricks";
                    if((i==x||i==X)&&(along%5==1||along%5==2)&&y>=3&&y<=5)s="light_blue_stained_glass";
                    p(i,y,k,s);
                }
        }
        void buttress(int x,int X,int z,boolean left){
            int out=left?x:X,mid=(x+X)/2;
            f(mid,1,z,mid,6,z+1,"stone_bricks");
            f(out,1,z,out,3,z+1,"stone_bricks");
            f(out,4,z,out,4,z+1,"stone_brick_stairs[facing="+(left?"east":"west")+"]");
            p(mid,7,z,"polished_andesite_slab[type=top]");
        }
        void bay(int z){
            for(int x:new int[]{13,34}){
                f(x,1,z,x,8,z,"polished_andesite");
                p(x,1,z,"chiseled_stone_bricks");
                p(x,8,z,"cut_sandstone");
                p(x+(x<20?1:-1),3,z,"wall_torch[facing="+(x<20?"east":"west")+"]");
            }
            // Interior transverse pointed arch, open below its step-corbelled stone ribs.
            for(int x=13;x<=34;x++){
                int h=8+(Math.min(x-13,34-x)+1)/2;
                p(x,h,z,"smooth_sandstone");
                if(x%2==0)p(x,h+1,z,"chiseled_stone_bricks");
            }
            f(23,10,z,23,12,z,"chain[axis=y]");
            p(23,9,z,"lantern[hanging=true]");
        }
        void portal(int x){
            f(x,0,0,x,0,4,"cut_sandstone");f(x,1,0,x,2,4,"air");
            String s="dark_oak_door[facing=north,hinge=left,open=false,powered=false,half=";
            p(x,1,5,s+"lower]");p(x,2,5,s+"upper]");
            p(x,3,5,"chiseled_stone_bricks");
            for(int xx:new int[]{x-1,x+1}){
                f(xx,1,4,xx,3,4,"polished_andesite");
                p(xx,4,4,"stone_brick_stairs[facing="+(xx<x?"east":"west")+"]");
            }
            p(x,5,4,"chiseled_stone_bricks");p(x,4,4,"lantern[hanging=true]");
        }
        void tower(int x,int z,int X,int Z,int h,boolean spire){
            f(x+1,1,z+1,X-1,h,Z-1,"air");wall(x,z,X,Z,h);
            for(int y=4;y<h;y+=4)f(x+2,y,z+1,X-1,y,Z-1,"spruce_planks");
            for(int y=1;y<=h;y++)p(x+1,y,z+2,"ladder[facing=east]");
            f(x,h+1,z,X,h+1,Z,"stone_bricks");
            if(spire){
                for(int t=0;t<4;t++)for(int i=x+t;i<=X-t;i++)for(int k=z+t;k<=Z-t;k++)
                    if(i==x+t||i==X-t||k==z+t||k==Z-t){
                        String s=k==z+t?"south":k==Z-t?"north":i==x+t?"east":"west";
                        p(i,h+2+t,k,"dark_prismarine_stairs[facing="+s+"]");
                    }
                p((x+X)/2,h+6,(z+Z)/2,"chiseled_stone_bricks");
                p((x+X)/2,h+7,(z+Z)/2,"lightning_rod[facing=up]");
            }else {
                for(int i=x;i<=X;i++)for(int k=z;k<=Z;k++)
                    if((i==x||i==X||k==z||k==Z)&&(i+k)%2==0)p(i,h+2,k,"chiseled_stone_bricks");
                p((x+X)/2,h+2,(z+Z)/2,"bell[facing=north,attachment=floor,powered=false]");
            }
        }
    }
}

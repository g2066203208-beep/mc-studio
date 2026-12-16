package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** Native 16×16 spring yard. Place enclosure and solids first, then source water. */
public final class CapitalBathCourtyard {
    private CapitalBathCourtyard(){}
    public static Blueprint build(Facing facing){
        var a=new Parcel();
        a.build();
        var cells=a.blocks.entrySet().stream().map(e->new Cell(rotate(e.getKey(),facing),rotate(e.getValue(),facing)))
            .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
        var entry=new Entrance(rotate(new Pos(11,1,2),facing),rotate(new Pos(11,1,0),facing),facing);
        return new Blueprint(16,16,8,cells,List.of(entry));
    }
    private static Pos rotate(Pos p,Facing f){return switch(f){
        case NORTH->p;
        case EAST->new Pos(15-p.z(),p.y(),p.x());
        case SOUTH->new Pos(15-p.x(),p.y(),15-p.z());
        case WEST->new Pos(p.z(),p.y(),15-p.x());
    };}
    private static String rotate(String s,Facing facing){
        for(var f:Facing.values())if(s.contains("facing="+f.key()))
            return s.replace("facing="+f.key(),"facing="+f.rotate(facing).key());
        if(facing.ordinal()%2!=0){
            if(s.contains("axis=x"))return s.replace("axis=x","axis=z");
            if(s.contains("axis=z"))return s.replace("axis=z","axis=x");
        }
        return s;
    }
    private static final class Parcel{
        final Map<Pos,String> blocks=new HashMap<>();
        void p(int x,int y,int z,String s){
            if(x<0||x>15||z<0||z>15||y<0||y>7)throw new IllegalArgumentException("Bath bounds");
            blocks.put(new Pos(x,y,z),"minecraft:"+s);
        }
        void rect(int x,int y,int z,int X,int Y,int Z,String s){
            for(int i=x;i<=X;i++)for(int j=y;j<=Y;j++)for(int k=z;k<=Z;k++)p(i,j,k,s);
        }
        void build(){
            rect(1,0,0,14,0,14,"polished_andesite");
            rect(1,1,0,14,4,14,"air");
            rect(10,0,0,12,0,8,"cut_sandstone");
            // Tall open timber gateway, two-block-wide entrance, no fake door asset.
            for(int x:new int[]{9,13}){
                p(x,1,2,"chiseled_stone_bricks");
                rect(x,2,2,x,4,2,"stripped_dark_oak_log[axis=y]");
            }
            rect(9,4,2,13,4,2,"stripped_dark_oak_log[axis=x]");
            rect(8,5,1,14,5,3,"dark_oak_slab[type=bottom]");
            p(10,3,2,"lantern[hanging=true]");p(12,3,2,"lantern[hanging=true]");
            // Main spring is deliberately asymmetric, with a bevelled dry corner and native descending treads.
            basin(2,4,9,11,5,10,"polished_andesite","mossy_stone_bricks");
            // Keep one interior corner as a rooted stone step-out instead of a rectangular swimming pool.
            p(3,1,5,"mossy_stone_bricks");p(3,2,5,"polished_andesite_slab[type=bottom]");
            // Second warm soaking basin nearest the open treatment bench.
            basin(11,9,14,13,12,12,"polished_diorite","stone_bricks");
            p(13,1,10,"stone_bricks");p(13,2,10,"polished_diorite_slab[type=bottom]");
            // Deck steps share a solid dry landing; both baths remain independently contained.
            p(5,1,12,"spruce_stairs[facing=north]");p(12,1,14,"spruce_stairs[facing=north]");
            rect(4,1,13,7,1,14,"spruce_planks");
            rect(10,0,9,10,0,14,"gravel");
            alcove();
            planter(2,1,2);planter(6,1,2);planter(1,1,10);planter(14,1,5);planter(14,1,7);
            p(1,1,5,"mossy_cobblestone");p(1,2,5,"azalea_leaves[persistent=true,distance=1]");
            p(9,1,14,"stone_bricks");p(9,2,14,"lantern");
            // A real, visible steam-like smoke plume from a vent set away from the bathing steps.
            p(8,1,13,"stone_bricks");p(8,2,13,"campfire[lit=true,signal_fire=false,waterlogged=false]");
            p(8,2,12,"stone_brick_wall");p(8,2,14,"stone_brick_wall");p(7,2,13,"stone_brick_wall");
        }
        void basin(int x,int z,int X,int Z,int stepX,int lowerZ,String floor,String trim){
            rect(x,0,z,X,0,Z,floor);
            for(int i=x;i<=X;i++)for(int k=z;k<=Z;k++){
                boolean edge=i==x||i==X||k==z||k==Z;
                p(i,1,k,edge?trim:"water[level=0]");
                if(edge)p(i,2,k,floor+"_slab[type=bottom]");
            }
            // Full y=1 edge remains intact underneath the upper stair. No opening into the street.
            p(stepX,2,Z,"stone_brick_stairs[facing=south,waterlogged=false]");
            p(stepX,1,lowerZ,"stone_brick_stairs[facing=south,waterlogged=true]");
        }
        void planter(int x,int y,int z){
            p(x,y,z,"moss_block");p(x,y+1,z,(x+z)%2==0?"azalea":"flowering_azalea");
        }
        void alcove(){
            for(int x:new int[]{1,7})for(int z:new int[]{12,14}){
                p(x,1,z,"stone_bricks");rect(x,2,z,x,4,z,"stripped_spruce_log[axis=y]");
            }
            rect(1,5,11,7,5,14,"spruce_slab[type=top]");
            rect(2,6,12,6,6,13,"dark_oak_slab[type=bottom]");
            p(3,4,13,"lantern[hanging=true]");p(6,4,13,"lantern[hanging=true]");
            p(2,1,13,"spruce_stairs[facing=east]");p(2,1,14,"spruce_stairs[facing=east]");
            p(6,1,13,"spruce_stairs[facing=west]");p(6,1,14,"spruce_stairs[facing=west]");
            p(2,1,12,"barrel[facing=east,open=false]");p(7,1,13,"crafting_table");
        }
    }
}

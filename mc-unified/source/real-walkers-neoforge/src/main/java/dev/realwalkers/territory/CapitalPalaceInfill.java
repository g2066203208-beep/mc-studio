package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** Additive redesign overlay for the existing 48-square capital palace. Apply after its base blueprint. */
public final class CapitalPalaceInfill {
    private CapitalPalaceInfill(){}
    public static Blueprint build(Facing facing){
        var p=new Overlay();
        p.lodge(9,11,18,16,10,true);
        p.lodge(29,11,38,16,37,false);
        p.portal();
        p.ridge();
        p.courtDetails();
        return p.finish(facing);
    }
    private static final class Overlay{
        final Map<Pos,String> cells=new HashMap<>();
        void p(int x,int y,int z,String s){
            if(x<0||x>=48||z<0||z>=48||y<0)throw new IllegalArgumentException("out of palace plot");
            cells.put(new Pos(x,y,z),"minecraft:"+s);
        }
        void box(int x,int y,int z,int X,int Y,int Z,String s){
            for(int i=x;i<=X;i++)for(int j=y;j<=Y;j++)for(int k=z;k<=Z;k++)p(i,j,k,s);
        }
        void lodge(int x,int z,int X,int Z,int door,boolean market){
            String beam=market?"stripped_dark_oak_log[axis=y]":"polished_andesite";
            String wall=market?"bricks":"smooth_sandstone";
            String roof=market?"dark_oak":"dark_prismarine";
            box(x,0,z,X,0,Z,market?"spruce_planks":"polished_andesite");
            for(int i=x;i<=X;i++)for(int k=z;k<=Z;k++){
                if(i!=x&&i!=X&&k!=z&&k!=Z)continue;
                boolean pier=((i-x)%3==0)||(i==x||i==X)&&(k==z||k==Z);
                p(i,1,k,"stone_bricks");
                p(i,2,k,pier?beam:(k==z||k==Z)?"light_gray_stained_glass":wall);
                p(i,3,k,pier?beam:wall);
                p(i,4,k,"cut_sandstone");
            }
            p(door,1,z,"spruce_door[facing=north,half=lower,hinge=left,open=false,powered=false]");
            p(door,2,z,"spruce_door[facing=north,half=upper,hinge=left,open=false,powered=false]");
            p(door,3,z,"chiseled_stone_bricks");
            for(int k=z-1;k<=Z+1;k++){
                int y=5+Math.min(k-z+1,Z+1-k);
                String style=k==z+2||k==z+3?roof+"_slab[type=top]":roof+"_stairs[facing="+(k<z+3?"south":"north")+"]";
                box(x-1,y,k,X+1,y,k,style);
                if(y>5){
                    box(x,5,k,x,y-1,k,wall);box(X,5,k,X,y-1,k,wall);
                }
            }
            if(market){
                // Counter with merchandise facing the courtyard; trade barrels reachable from behind.
                box(x+3,1,z+1,X-2,1,z+1,"barrel[facing=north,open=false]");
                p(x+4,2,z+1,"flower_pot");p(x+6,2,z+1,"lantern");
                p(X-2,1,Z-1,"crafting_table");p(X-3,1,Z-1,"hay_block");
                for(int i=x+3;i<X;i++)p(i,4,z-1,(i-x)%2==0?"red_wool":"white_wool");
                p(X-1,3,z-1,"lantern[hanging=true]");
            }else{
                box(x+1,1,Z-1,x+6,2,Z-1,"bookshelf");
                box(x+2,1,z+2,x+5,1,z+2,"spruce_slab[type=top]");
                p(x+2,1,z+1,"spruce_stairs[facing=south]");
                p(x+5,1,z+1,"spruce_stairs[facing=south]");
                p(x+6,1,z+2,"lectern[facing=west,has_book=false,powered=false]");
                p(X-2,1,Z-2,"cartography_table");
                p(x+3,1,z+1,"lantern");
            }
        }
        void portal(){
            // Width-six ceremonial axis has no edit above grade, and neither door is replaced.
            for(int x:new int[]{20,27}){
                box(x,1,16,x,2,18,"chiseled_stone_bricks");
                box(x,3,16,x,7,17,"polished_andesite");
                p(x,4,15,"wall_torch[facing=north]");
                p(x,8,16,"cut_sandstone");
                p(x,9,16,"polished_andesite_slab[type=bottom]");
            }
            box(20,8,17,27,8,17,"cut_sandstone");
            box(19,9,17,28,9,17,"stone_brick_stairs[facing=south]");
            box(20,10,17,27,10,17,"dark_prismarine_slab[type=bottom]");
            box(22,11,17,25,11,17,"smooth_sandstone");
            box(23,12,17,24,12,17,"dark_prismarine_stairs[facing=south]");
            p(23,7,17,"lantern[hanging=true]");p(24,7,17,"lantern[hanging=true]");
        }
        void ridge(){
            box(19,17,20,28,17,38,"dark_prismarine_slab[type=top]");
            box(20,18,20,27,18,38,"stone_brick_slab[type=bottom]");
            box(22,19,20,25,19,38,"dark_prismarine_slab[type=bottom]");
            for(int z=20;z<=38;z++)for(int x:new int[]{20,27}){
                if((z-20)%3==0)p(x,19,z,"chiseled_stone_bricks");
            }
            for(int z:new int[]{20,38})for(int x:new int[]{22,25}){
                p(x,20,z,"polished_andesite");p(x,21,z,"lightning_rod[facing=up]");
            }
        }
        void courtDetails(){
            // New patterned edging keeps the two existing water pools wholly intact.
            for(int z=1;z<16;z++){
                p(21,0,z,(z%3==0)?"chiseled_stone_bricks":"cut_sandstone");
                p(26,0,z,(z%3==0)?"chiseled_stone_bricks":"cut_sandstone");
            }
            for(int x:new int[]{18,29})for(int z:new int[]{3,8}){
                p(x,1,z,"stone_bricks");p(x,2,z,"flower_pot");
            }
            for(int z=0;z<=10;z++)for(int x:new int[]{10,37})p(x,0,z,"polished_granite");
        }
        private static Pos r(Pos p,Facing f){
            return switch(f){
                case NORTH->p;case EAST->new Pos(47-p.z(),p.y(),p.x());
                case SOUTH->new Pos(47-p.x(),p.y(),47-p.z());case WEST->new Pos(p.z(),p.y(),47-p.x());
            };
        }
        private static String rotate(String s,Facing facing){
            for(var f:Facing.values())if(s.contains("facing="+f.key()))
                return s.replace("facing="+f.key(),"facing="+f.rotate(facing).key());
            return s;
        }
        Blueprint finish(Facing f){
            var base=CapitalPalaceBlueprint.build(f);
            var edits=cells.entrySet().stream().map(e->new Cell(r(e.getKey(),f),rotate(e.getValue(),f)))
                .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
            return new Blueprint(48,48,Math.max(base.height(),22),edits,base.entrances());
        }
    }
}

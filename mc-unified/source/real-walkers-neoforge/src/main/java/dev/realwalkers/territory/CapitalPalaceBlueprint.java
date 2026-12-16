package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** Three-by-three-chunk medieval court. Coordinates are local to finished grade. */
public final class CapitalPalaceBlueprint {
    public static final int SIZE=48;
    private CapitalPalaceBlueprint(){}
    public static Blueprint build(Facing facing){
        var p=new Plot();
        p.court();
        p.house(12,18,35,39,9,"smooth_sandstone","polished_andesite","dark_oak","polished_andesite");
        p.house(3,19,11,38,7,"white_terracotta","stripped_spruce_log","spruce","spruce_planks");
        p.house(36,21,44,38,6,"bricks","stripped_dark_oak_log","dark_oak","spruce_planks");
        p.tower(3,13,11,21,12,"dark_prismarine");
        p.tower(36,15,44,23,10,"dark_oak");
        p.tower(29,39,37,46,14,"dark_prismarine");
        p.door(23,18,false,"dark_oak");
        p.door(24,18,true,"dark_oak");
        p.door(7,13,false,"spruce");
        p.door(40,15,false,"spruce");
        p.door(33,39,false,"dark_oak");
        p.connect(11,12,24);p.connect(35,36,26);
        p.connect(32,34,39);
        p.interiors();
        return p.finish(facing);
    }
    private static final class Plot{
        final Map<Pos,String> b=new HashMap<>();
        final List<Entrance> entrances=new ArrayList<>();
        void put(int x,int y,int z,String state){
            if(x<0||x>=SIZE||z<0||z>=SIZE||y<0)throw new IllegalArgumentException("PALACE "+x+","+y+","+z);
            b.put(new Pos(x,y,z),"minecraft:"+state);
        }
        void fill(int x,int y,int z,int X,int Y,int Z,String block){
            for(int i=x;i<=X;i++)for(int k=z;k<=Z;k++)for(int j=y;j<=Y;j++)put(i,j,k,block);
        }
        void court(){
            fill(2,0,0,45,0,17,"bricks");
            fill(2,1,0,45,3,17,"air");
            fill(2,0,1,2,0,17,"stone_bricks");fill(45,0,1,45,0,17,"stone_bricks");
            for(int x=3;x<45;x++)for(int z=2;z<17;z++){
                if(z==3||z==11||z==16)put(x,0,z,"cut_sandstone");
                else if((x+3*z)%13==0)put(x,0,z,"terracotta");
            }
            fill(21,0,0,26,0,17,"polished_granite");
            for(int x:new int[]{4,17,30,43}){
                put(x,1,2,"polished_andesite");put(x,2,2,"lantern");
            }
            // Glazed blue courtyard inlays preserve the broad straight main approach.
            for(int x:new int[]{12,31}){
                fill(x,1,5,x+4,1,9,"stone_bricks");
                fill(x+1,1,6,x+3,1,8,"light_blue_stained_glass");
                put(x+2,1,7,"chiseled_stone_bricks");
            }
        }
        void house(int x,int z,int X,int Z,int h,String infill,String beam,String roof,String floor){
            fill(x,0,z,X,0,Z,floor);fill(x+1,1,z+1,X-1,h,Z-1,"air");
            for(int y=1;y<=h;y++)for(int i=x;i<=X;i++)for(int k=z;k<=Z;k++){
                if(i!=x&&i!=X&&k!=z&&k!=Z)continue;
                int n=(i==x||i==X)?k-z:i-x;
                String s=y<=2?"stone_bricks":y%4==0?"cut_sandstone":n%4==0?beam:infill;
                if((y==3||y==5||y==6)&&n%4==2)s="light_blue_stained_glass";
                put(i,y,k,s);
            }
            for(int i=x-1;i<=X+1;i++){
                int rise=Math.min(i-x+1,X+1-i); // Cap broad civic spans rather than creating a high-rise ridge.
                int yp=h+Math.min(rise,7)+1;
                String slope=rise>=7?roof+"_slab[type=bottom]":roof+"_stairs[facing="+(i<(x+X+1)/2?"east":"west")+"]";
                fill(i,yp,z-1,i,yp,Z+1,slope);
                if(i>=x&&i<=X){fill(i,h+1,z,i,yp-1,z,infill);fill(i,h+1,Z,i,yp-1,Z,infill);}
            }
        }
        void tower(int x,int z,int X,int Z,int h,String roof){
            fill(x,0,z,X,0,Z,"polished_andesite");
            fill(x+1,1,z+1,X-1,h,Z-1,"air");
            for(int y=1;y<=h;y++)for(int i=x;i<=X;i++)for(int k=z;k<=Z;k++){
                if(i!=x&&i!=X&&k!=z&&k!=Z)continue;
                String s=y<3||y%5==0?"stone_bricks":"smooth_sandstone";
                if(y>=5&&y%5<=2&&(i==(x+X)/2||k==(z+Z)/2))s="light_blue_stained_glass";
                put(i,y,k,s);
            }
            fill(x,h+1,z,X,h+1,Z,"stone_bricks");
            for(int n=0;n<=3;n++){
                int a=x+n,c=z+n,A=X-n,C=Z-n;
                for(int i=a;i<=A;i++)for(int k=c;k<=C;k++)if(i==a||i==A||k==c||k==C){
                    String face=k==c?"south":k==C?"north":i==a?"east":"west";
                    put(i,h+2+n,k,roof+"_stairs[facing="+face+"]");
                }
            }
            put((x+X)/2,h+6,(z+Z)/2,"lightning_rod[facing=up]");
            for(int y=1;y<=h;y++)put(x+1,y,z+2,"ladder[facing=east]");
            for(int y=4;y<h;y+=4){
                fill(x+2,y,z+1,X-1,y,Z-1,"spruce_planks");
                put(x+1,y,z+3,"spruce_planks");
            }
            put(x+4,1,z+2,"lantern");
        }
        void connect(int x,int X,int z){
            fill(x,0,z,X,0,z+1,"polished_andesite");fill(x,1,z,X,3,z+1,"air");
            fill(x,4,z,X,4,z+1,"stone_bricks");
        }
        void door(int x,int z,boolean right,String material){
            String cfg="[facing=north,hinge="+(right?"right":"left")+",open=false,powered=false,half=";
            put(x,1,z,material+"_door"+cfg+"lower]");put(x,2,z,material+"_door"+cfg+"upper]");
            fill(x,3,z,x,3,z,"chiseled_stone_bricks");
            if(z>=30)return; // rear tower access opens from the main hall; not an exterior road portal.
            for(int k=0;k<z;k++){
                put(x,0,k,"polished_granite");fill(x,1,k,x,2,k,"air");
            }
            entrances.add(new Entrance(new Pos(x,1,z),new Pos(x,1,0),Facing.NORTH));
        }
        void interiors(){
            // Grand carpet axis from street to dais; overhead gallery uses a separate accessible stair.
            fill(23,0,19,24,0,37,"red_glazed_terracotta[facing=north]");
            fill(20,1,36,27,1,38,"polished_andesite");
            put(23,2,37,"lectern[facing=north,has_book=false,powered=false]");
            put(24,2,37,"dark_oak_stairs[facing=south]");
            for(int z:new int[]{22,26,30,34}){
                for(int x:new int[]{15,32}){
                    fill(x,1,z,x,7,z,"polished_andesite");
                    put(x+(x<20?1:-1),2,z,"wall_torch[facing="+(x<20?"east":"west")+"]");
                }
                fill(17,1,z,21,1,z,"dark_oak_stairs[facing=north]");
                fill(26,1,z,30,1,z,"dark_oak_stairs[facing=north]");
            }
            fill(13,5,31,34,5,38,"dark_oak_planks");
            for(int j=0;j<5;j++){
                int z=25+j; fill(14,1,z,14,1+j,z,"dark_oak_planks");
                put(14,1+j,z,"dark_oak_stairs[facing=south]");
            }
            fill(14,5,30,14,5,32,"dark_oak_planks");
            for(int x=16;x<=31;x++)put(x,6,31,"dark_oak_fence");
            // Plaster/timber west wing: council, records and study.
            fill(4,1,34,5,3,37,"bookshelf");fill(8,1,28,9,1,34,"spruce_slab[type=top]");
            put(5,1,24,"lectern[facing=east]");put(9,1,35,"cartography_table");put(6,1,35,"barrel[facing=north]");
            // Red masonry east wing: service kitchens, bake area and storage.
            for(int z:new int[]{29,32,35})put(43,1,z,"smoker[facing=west]");
            fill(39,1,30,39,1,34,"spruce_slab[type=top]");
            fill(42,1,37,43,2,37,"barrel[facing=west]");
            put(41,1,26,"crafting_table");put(42,1,26,"cauldron");
            for(int z=29;z<=35;z++)put(44,6,z,"bricks");
            fill(43,7,34,44,12,35,"bricks");fill(43,13,34,44,13,35,"brick_slab[type=bottom]");
        }
        Pos rotate(Pos p,Facing f){
            return switch(f){
                case NORTH->p;case EAST->new Pos(47-p.z(),p.y(),p.x());
                case SOUTH->new Pos(47-p.x(),p.y(),47-p.z());case WEST->new Pos(p.z(),p.y(),47-p.x());
            };
        }
        String rotate(String s,Facing f){
            for(var dir:Facing.values())if(s.contains("facing="+dir.key()))
                return s.replace("facing="+dir.key(),"facing="+dir.rotate(f).key());
            return s;
        }
        Blueprint finish(Facing f){
            var cells=b.entrySet().stream().map(e->new Cell(rotate(e.getKey(),f),rotate(e.getValue(),f)))
                .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
            var portals=entrances.stream().map(e->new Entrance(rotate(e.lowerDoor(),f),rotate(e.approach(),f),f)).toList();
            return new Blueprint(SIZE,SIZE,1+cells.stream().mapToInt(c->c.pos().y()).max().orElse(0),cells,portals);
        }
    }
}

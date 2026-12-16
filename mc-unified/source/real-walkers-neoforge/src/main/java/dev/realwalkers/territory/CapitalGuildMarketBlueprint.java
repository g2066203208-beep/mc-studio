package dev.realwalkers.territory;

import java.util.*;
import java.util.regex.Pattern;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** Four-chunk guild complex: timber great hall, covered stalls, and a brick warehouse beyond its forecourt. */
public final class CapitalGuildMarketBlueprint {
    private static final String FRAME="stripped_dark_oak_log[axis=y]", OAK="stripped_oak_log[axis=y]",
        QUOIN="stone_bricks", FLOOR="spruce_planks", BRICK="bricks";
    private static final Pattern DIR=Pattern.compile("(?<=facing=)(north|east|south|west)");
    private CapitalGuildMarketBlueprint(){}
    public static Blueprint build(Facing facing){
        Objects.requireNonNull(facing);
        Layout b=new Layout();
        paving(b);hall(b);arcade(b);warehouse(b);
        return b.finish(facing);
    }

    private static void paving(Layout b){
        // Fully built apron, with masonry wheel tracks instead of a blank turf pad.
        for(int x=0;x<32;x++)for(int z=0;z<32;z++){
            String s=z==0||z==31||x==0||x==31?"stone_bricks":
                ((x==17||x==19)&&z>=6)?"polished_andesite":
                (x>=16&&z>=12&&z<=17&&(z==12||z==17||x==30))?"cracked_stone_bricks":
                ((x+2*z)%13==0)?"granite":"bricks";
            b.p(x,0,z,s);
        }
        for(int z=7;z<=28;z+=7)b.p(18,0,z,"chiseled_stone_bricks");
        b.fill(8,0,0,10,0,6,"polished_andesite");
        b.fill(13,0,0,15,0,6,"polished_andesite");
        b.fill(25,0,0,27,0,14,"polished_andesite");
        // Working forecourt equipment clear of the two continuous traffic strips.
        for(int z:new int[]{13,16,19,24,28}){
            b.p(21,1,z,"barrel[facing=up]");b.p(21,2,z,"spruce_trapdoor[facing=west,half=bottom,open=false,powered=false,waterlogged=false]");
        }
        for(int z:new int[]{11,18,26})b.p(16,1,z,"stone_brick_wall");
        for(int z:new int[]{11,18,26})b.p(16,2,z,"lantern[hanging=false,waterlogged=false]");
        b.p(20,1,30,"crafting_table");b.p(21,1,30,"barrel[facing=east]");
        for(int x=2;x<=14;x+=4)b.p(x,1,30,"spruce_fence");
    }

    private static void hall(Layout b){
        b.fill(2,0,6,15,0,28,FLOOR);
        for(int x=2;x<=15;x++)for(int z=6;z<=28;z++){
            if(x!=2&&x!=15&&z!=6&&z!=28)continue;
            for(int y=1;y<=12;y++){
                boolean front=z==6||z==28;
                int r=front?(x-2)%4:(z-6)%5;
                String id=y<=2?(r==0?QUOIN:"andesite"):
                    r==0?FRAME:y%4==0?"dark_oak_planks":
                    r==2&&(y==3||y==6||y==7||y==10||y==11)?"light_gray_stained_glass":"white_terracotta";
                b.p(x,y,z,id);
            }
        }
        for(int z:new int[]{6,28})for(int x=2;x<=15;x++){
            int h=Math.min(x-2,15-x);
            for(int y=13;y<13+h;y++)b.p(x,y,z,x==8||x==9||y==13+h-1?FRAME:"white_terracotta");
        }
        // Tall entry lintel, copper-coloured framing band and visible structural beam joints.
        for(int x:new int[]{7,11,15})b.p(x,4,6,"chiseled_stone_bricks");
        for(int x=7;x<=11;x++)b.p(x,5,5,"dark_oak_slab[type=bottom]");
        b.p(9,4,5,"lantern[hanging=true,waterlogged=false]");
        for(int x:new int[]{8,9})for(int y=9;y<=12;y++)b.p(x,y,6,"light_blue_stained_glass");
        b.door(9,6,"dark_oak","left");
        b.door(14,6,"spruce","right");
        for(int z=5;z>=3;z--){
            b.p(7,0,z,"andesite");b.p(11,0,z,"andesite");
        }
        for(int z=5;z<=29;z++)for(int x=1;x<=16;x++){
            int raised=Math.min(x-1,16-x);
            if(x==8||x==9)b.p(x,13+raised,z,"dark_oak_slab[type=top]");
            else b.p(x,13+raised,z,stair("dark_oak",x<8?Facing.EAST:Facing.WEST));
        }
        // Actual oak tie-beams support the open central aisle instead of a filled storey.
        for(int z:new int[]{9,16,23,27}){
            b.fill(3,11,z,14,11,z,"stripped_oak_log[axis=x]");
            for(int x=4;x<=13;x++){
                int raised=Math.min(x-3,14-x);
                b.p(x,11+raised,z,"dark_oak_planks");
            }
            b.p(8,10,z,"lantern[hanging=true,waterlogged=false]");
        }
        for(int z:new int[]{9,14,20,26}){
            b.p(5,1,z,"barrel[facing=east]");b.p(5,1,z+1,"dark_oak_slab[type=top]");
            b.p(12,1,z,"barrel[facing=west]");b.p(12,1,z+1,"spruce_slab[type=top]");
        }
        b.p(11,1,26,"lectern[facing=north,has_book=false,powered=false]");
        b.fill(3,5,14,6,5,27,"spruce_planks"); // one side gallery, not a ceiling over the market
        for(int z=14;z<=27;z++)b.p(6,6,z,"spruce_fence");
        b.fill(4,5,13,5,5,14,"spruce_planks");
        for(int i=0;i<5;i++){
            int y=1+i,z=8+i;
            b.p(4,y,z,stair("spruce",Facing.SOUTH));
        }
        for(int z:new int[]{18,22,26}){b.p(3,6,z,"bookshelf");b.p(4,6,z,"barrel[facing=east]");}
        b.p(5,6,25,"lectern[facing=east,has_book=false,powered=false]");
    }

    private static void arcade(Layout b){
        // Retain 3 clear north-south lanes: between stalls, and along both sides of market hall.
        for(int z:new int[]{3,7,11})for(int x:new int[]{20,30}){
            b.p(x,1,z,"chiseled_stone_bricks");b.fill(x,2,z,x,3,z,OAK);
            b.p(x,4,z,"stone_brick_slab[type=top]");
        }
        for(int z=2;z<=12;z++)for(int x=19;x<=31;x++){
            int tier=x<=22||x>=28?0:x<=24||x>=26?1:2;
            b.p(x,5+tier,z,x==25?"spruce_slab[type=top]":stair("spruce",x<25?Facing.EAST:Facing.WEST));
        }
        for(int z:new int[]{3,7,11}){
            b.fill(20,5,z,30,5,z,"stripped_oak_log[axis=x]");
            b.p(24,4,z,"lantern[hanging=true,waterlogged=false]");
            b.p(28,4,z,"lantern[hanging=true,waterlogged=false]");
        }
        for(int z:new int[]{4,8}){
            stall(b,21,z,"red_wool","yellow_wool");
            stall(b,29,z,"light_gray_wool","green_wool");
        }
    }
    private static void stall(Layout b,int x,int z,String a,String c){
        for(int k=0;k<3;k++){
            b.p(x,1,z+k,k==1?"barrel[facing=up]":"oak_slab[type=top]");
            b.p(x,3,z+k,k%2==0?a:c);
        }
        b.p(x,2,z,"spruce_fence");b.p(x,2,z+2,"spruce_fence");
        b.p(x==21?22:28,3,z+1,c); // small scalloped lip without closing the aisle below it
    }

    private static void warehouse(Layout b){
        b.fill(22,0,14,30,0,29,"smooth_stone");
        for(int x=22;x<=30;x++)for(int z=14;z<=29;z++){
            if(x!=22&&x!=30&&z!=14&&z!=29)continue;
            for(int y=1;y<=8;y++){
                boolean quoin=(x==22||x==30)&&(z==14||z==29);
                String id=quoin||y==1||y==8?QUOIN:y==5?"polished_granite":BRICK;
                if((y==3||y==6||y==7)&&(x==24||x==28)&&z==14)id="gray_stained_glass";
                if((y==3||y==6)&&(x==22||x==30)&&(z==17||z==23||z==27))id="glass";
                b.p(x,y,z,id);
            }
        }
        b.door(26,14,"spruce","left");
        b.p(26,3,14,"chiseled_stone_bricks");
        b.p(26,4,13,"lantern[hanging=true,waterlogged=false]");
        b.p(26,5,13,"spruce_slab[type=bottom]");b.p(26,5,14,"spruce_planks");
        for(int z=13;z<=30;z++)for(int x=21;x<=31;x++){
            int h=Math.min(x-21,31-x);
            b.p(x,9+h,z,x==26?"brick_slab[type=top]":stair("brick",x<26?Facing.EAST:Facing.WEST));
            if((z==14||z==29)&&x>=22&&x<=30)
                for(int y=9;y<9+h;y++)b.p(x,y,z,x==26?FRAME:BRICK);
        }
        b.p(26,11,14,"iron_bars");b.p(26,12,14,"iron_bars");
        for(int z:new int[]{17,21,25,28})for(int x:new int[]{23,29}){
            b.p(x,1,z,"barrel[facing="+(x==23?"east":"west")+"]");
            b.p(x,2,z,"spruce_slab[type=top]");
        }
        b.fill(23,4,23,29,4,28,"spruce_planks");
        for(int x=23;x<=29;x++)if(x!=27)b.p(x,5,23,"spruce_fence");
        for(int i=0;i<4;i++)b.p(27,1+i,19+i,stair("spruce",Facing.SOUTH));
        for(int x=23;x<=29;x+=2)b.p(x,5,27,"barrel[facing=north]");
    }

    private static String stair(String type,Facing f){
        return type+"_stairs[facing="+f.key()+",half=bottom,shape=straight,waterlogged=false]";
    }
    private static final class Layout {
        final Map<Pos,String> blocks=new HashMap<>();
        final List<Entrance> doors=new ArrayList<>();
        void p(int x,int y,int z,String id){
            if(x<0||x>=32||z<0||z>=32||y<0)throw new IllegalArgumentException("guild plot bounds");
            blocks.put(new Pos(x,y,z),"minecraft:"+id);
        }
        void fill(int xa,int ya,int za,int xb,int yb,int zb,String id){
            for(int x=xa;x<=xb;x++)for(int y=ya;y<=yb;y++)for(int z=za;z<=zb;z++)p(x,y,z,id);
        }
        void door(int x,int z,String wood,String hinge){
            var s=wood+"_door[facing=north,hinge="+hinge+",open=false,powered=false,half=";
            p(x,1,z,s+"lower]");p(x,2,z,s+"upper]");
            doors.add(new Entrance(new Pos(x,1,z),new Pos(x,1,0),Facing.NORTH));
        }
        Pos rot(Pos p,Facing f){return switch(f){
            case NORTH->p;case EAST->new Pos(31-p.z(),p.y(),p.x());
            case SOUTH->new Pos(31-p.x(),p.y(),31-p.z());case WEST->new Pos(p.z(),p.y(),31-p.x());};}
        String rot(String s,Facing f){
            String v=DIR.matcher(s).replaceAll(m->Facing.valueOf(m.group().toUpperCase(Locale.ROOT)).rotate(f).key());
            if(f.ordinal()%2!=0){if(v.contains("axis=x"))v=v.replace("axis=x","axis=z");else if(v.contains("axis=z"))v=v.replace("axis=z","axis=x");}
            return v;
        }
        Blueprint finish(Facing f){
            var cells=blocks.entrySet().stream().map(e->new Cell(rot(e.getKey(),f),rot(e.getValue(),f)))
                .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
            return new Blueprint(32,32,cells.stream().mapToInt(c->c.pos().y()).max().orElseThrow()+1,cells,
                doors.stream().map(e->new Entrance(rot(e.lowerDoor(),f),rot(e.approach(),f),f)).toList());
        }
    }
}

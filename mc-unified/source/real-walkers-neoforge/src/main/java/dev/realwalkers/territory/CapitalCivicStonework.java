package dev.realwalkers.territory;

import java.util.*;
import java.util.regex.Pattern;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** Side-effect-free, native-block civic carvings. The caller owns grade, permissions, road clearance and placement. */
public final class CapitalCivicStonework {
    public enum Kind { CIVIC_SENTINEL, HERALDIC_RELIEF }
    private static final Pattern DIR=Pattern.compile("(?<=facing=)(north|east|south|west)");
    private static final String BRICK="stone_bricks", CRACK="cracked_stone_bricks", MOSS="mossy_stone_bricks";
    private static final String TUFF="polished_tuff", ANDESITE="polished_andesite", CARVED="chiseled_stone_bricks";
    private static final String WHITE="polished_diorite", DARK="deepslate_tiles";
    private CapitalCivicStonework(){}

    /** Facing marks the viewing side, not a door. y=0 is a prepared finished square or wall footing. */
    public static Blueprint build(Kind kind,Facing facing){
        Objects.requireNonNull(kind);Objects.requireNonNull(facing);
        Layout b=new Layout(7,kind==Kind.CIVIC_SENTINEL?7:4);
        if(kind==Kind.CIVIC_SENTINEL)sentinel(b);else relief(b);
        return b.blueprint(facing);
    }

    private static void sentinel(Layout b){
        // Square paving with recessed garden corners; give the sculpture one broad horizontal footing.
        for(int x=0;x<7;x++)for(int z=0;z<7;z++){
            boolean corner=(x<=1||x>=5)&&(z<=1||z>=5);
            b.p(x,0,z,corner?"coarse_dirt":(x==0||x==6||z==0||z==6)?"cobblestone":ANDESITE);
        }
        for(int[] p:new int[][]{{0,0},{6,0},{0,6},{6,6}})b.p(p[0],1,p[1],"fern");
        for(int[] p:new int[][]{{1,0},{5,6},{0,5},{6,1}})b.p(p[0],1,p[1],"moss_carpet");

        b.fill(1,1,1,5,1,5,BRICK);
        b.p(1,1,1,MOSS);b.p(5,1,5,CRACK);
        b.fill(2,2,2,4,2,4,BRICK);
        for(int x=2;x<=4;x++){
            b.p(x,2,1,stair("stone_brick",Facing.SOUTH,false));
            b.p(x,2,5,stair("stone_brick",Facing.NORTH,false));
        }
        for(int z=2;z<=4;z++){
            b.p(1,2,z,stair("stone_brick",Facing.EAST,false));
            b.p(5,2,z,stair("stone_brick",Facing.WEST,false));
        }
        b.p(3,1,1,CARVED);
        b.p(3,2,1,slab("polished_andesite",true));

        // Separate block boots, tapered robe, belt and a crease recessed between the boots.
        for(int x:new int[]{2,4}){
            b.p(x,3,2,stair("polished_andesite",Facing.SOUTH,false));
            b.fill(x,3,3,x,4,4,ANDESITE);
        }
        b.fill(2,4,3,4,6,4,TUFF);
        b.fill(2,5,2,4,6,2,ANDESITE);
        b.fill(2,6,2,4,6,2,BRICK);
        b.p(3,6,2,CARVED); // belt clasp
        b.p(3,4,4,CRACK);b.fill(3,4,5,3,8,5,BRICK); // rear cloak ridge
        b.fill(2,7,3,4,8,4,ANDESITE);
        b.p(2,8,2,stair("polished_andesite",Facing.SOUTH,true));
        b.p(4,8,2,stair("polished_andesite",Facing.SOUTH,true));

        // One loose sleeve, one bent sleeve bearing the carved charter; silhouettes differ with viewing angle.
        b.p(1,8,3,stair("polished_andesite",Facing.EAST,true));
        b.fill(1,6,3,1,7,4,TUFF);b.p(1,5,3,WHITE);
        b.p(5,8,3,stair("polished_andesite",Facing.WEST,true));
        b.fill(5,7,2,5,7,3,TUFF);b.p(5,6,2,WHITE);
        b.p(4,7,2,CARVED);b.p(4,7,1,slab("smooth_stone",true));

        // Villager reading: square hood/head, rounder stair-cut jaw, single separated brow and projecting nose.
        b.p(3,9,3,BRICK);b.fill(2,9,3,4,9,4,TUFF);
        b.fill(2,10,3,4,11,4,WHITE);
        b.p(2,10,2,stair("polished_diorite",Facing.SOUTH,false));
        b.p(4,10,2,stair("polished_diorite",Facing.SOUTH,false));
        b.p(3,10,2,WHITE);
        b.p(2,11,2,DARK);b.p(4,11,2,DARK);
        b.fill(3,10,1,3,11,1,WHITE);
        for(int x=2;x<=4;x++)b.p(x,12,2,slab("polished_andesite",false));
        for(int x=2;x<=4;x++)for(int z=3;z<=4;z++)
            b.p(x,12,z,slab(x==3?"polished_diorite":"polished_andesite",false));
    }

    private static void relief(Layout b){
        // Four depths: dark inset Z=3, bevel/back relief Z=2, sheaf Z=1, grain/tie accents Z=0.
        b.fill(0,0,2,6,0,3,BRICK);
        b.fill(0,1,3,6,6,3,TUFF);
        for(int x:new int[]{0,6})for(int y=1;y<=6;y++)b.p(x,y,2,y==2||y==5?CARVED:BRICK);
        b.fill(1,2,3,5,5,3,DARK);
        b.fill(2,1,3,4,6,3,DARK);
        for(int x=0;x<=6;x++){
            b.p(x,7,3,slab("stone_brick",false));
            b.p(x,6,2,stair("stone_brick",Facing.SOUTH,true));
        }
        b.p(0,0,2,MOSS);b.p(6,1,2,CRACK);
        b.p(3,1,2,stair("polished_andesite",Facing.SOUTH,false));
        b.fill(2,2,2,4,3,2,ANDESITE);
        b.fill(1,3,2,5,5,2,ANDESITE);
        b.fill(2,5,2,4,5,2,TUFF);
        // Raised wheatsheaf matched to a market: three diagonal stalk tips and a slightly offset tie.
        b.p(3,2,1,slab("smooth_sandstone",true));
        b.p(3,3,1,"cut_sandstone");b.p(3,4,1,"cut_sandstone");b.p(3,5,1,"chiseled_sandstone");
        b.p(2,4,1,stair("smooth_sandstone",Facing.EAST,false));
        b.p(4,4,1,stair("smooth_sandstone",Facing.WEST,false));
        b.p(2,5,1,slab("smooth_sandstone",false));
        b.p(4,5,1,slab("smooth_sandstone",true));
        b.p(2,3,1,slab("polished_andesite",true));
        b.p(3,3,0,slab("cut_sandstone",true));
        b.p(4,4,0,slab("cut_sandstone",false));
        b.p(1,4,2,stair("polished_andesite",Facing.EAST,true));
        b.p(5,3,2,stair("polished_andesite",Facing.WEST,false));
    }

    private static String stair(String stone,Facing f,boolean top){
        return stone+"_stairs[facing="+f.key()+",half="+(top?"top":"bottom")+",shape=straight,waterlogged=false]";
    }
    private static String slab(String stone,boolean top){
        return stone+"_slab[type="+(top?"top":"bottom")+",waterlogged=false]";
    }
    private static final class Layout {
        final int w,d; final Map<Pos,String> blocks=new HashMap<>();
        Layout(int w,int d){this.w=w;this.d=d;}
        void p(int x,int y,int z,String id){
            if(x<0||x>=w||z<0||z>=d||y<0)throw new IllegalArgumentException("Out of stonework bounds");
            blocks.put(new Pos(x,y,z),"minecraft:"+id);
        }
        void fill(int xa,int ya,int za,int xb,int yb,int zb,String id){
            for(int y=ya;y<=yb;y++)for(int z=za;z<=zb;z++)for(int x=xa;x<=xb;x++)p(x,y,z,id);
        }
        Pos rotate(Pos p,Facing f){return switch(f){
            case NORTH->p;
            case EAST->new Pos(d-1-p.z(),p.y(),p.x());
            case SOUTH->new Pos(w-1-p.x(),p.y(),d-1-p.z());
            case WEST->new Pos(p.z(),p.y(),w-1-p.x());
        };}
        Blueprint blueprint(Facing f){
            List<Cell> cells=blocks.entrySet().stream().map(e->new Cell(rotate(e.getKey(),f),
                DIR.matcher(e.getValue()).replaceAll(m->Facing.valueOf(m.group().toUpperCase(Locale.ROOT)).rotate(f).key())))
                .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
            return new Blueprint(f.ordinal()%2==0?w:d,f.ordinal()%2==0?d:w,
                cells.stream().mapToInt(c->c.pos().y()).max().orElseThrow()+1,cells,List.of());
        }
    }
}

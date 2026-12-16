package dev.realwalkers.territory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Vanilla-block, side-effect-free capital modules. Pass local y=0 to a prepared finished street grade. */
public final class VillageCapitalBlueprints {
    private VillageCapitalBlueprints() {}
    public enum Facing { NORTH, EAST, SOUTH, WEST;
        public Facing rotate(Facing clockwiseFromNorth){return values()[(ordinal()+clockwiseFromNorth.ordinal())%4];}
        public String key(){return name().toLowerCase(java.util.Locale.ROOT);}
    }
    public enum Type { HOUSE, INN, SHOP, MARKET, TOWN_HALL, GUARDHOUSE, PRISON, FARM, WORKSHOP, WAREHOUSE, SCHOOL, BATH, BARRACKS, SHRINE }
    public record Pos(int x,int y,int z) {}
    public record Cell(Pos pos,String blockState) {}
    /** approach is the cleared position on the front footprint edge, with a direct path to lowerDoor. */
    public record Entrance(Pos lowerDoor,Pos approach,Facing facing) {}
    public record Blueprint(int width,int depth,int height,List<Cell> cells,List<Entrance> entrances) {
        public Blueprint {cells=List.copyOf(cells);entrances=List.copyOf(entrances);}
    }
    private record Style(String foot,String beam,String infill,String sill,String roof,String floor,String glass,boolean fortified) {}
    private static final Style TIMBER=new Style("stone_bricks","stripped_spruce_log","white_terracotta","spruce_planks","dark_oak","spruce_planks","glass",false);
    private static final Style RED=new Style("cobbled_deepslate","dark_oak_log","bricks","cut_sandstone","spruce","dark_oak_planks","glass",false);
    private static final Style CIVIC=new Style("polished_andesite","stripped_dark_oak_log","smooth_sandstone","stone_bricks","dark_prismarine","polished_andesite","light_blue_stained_glass",false);
    private static final Style STONE=new Style("cobbled_deepslate","polished_basalt","stone_bricks","cracked_stone_bricks","dark_oak","polished_andesite","glass",true);
    private static final Style SPA=new Style("mossy_stone_bricks","stripped_dark_oak_log","light_gray_terracotta","cut_sandstone","spruce","polished_diorite","glass",false);
    private static final Pattern DIRECTION=Pattern.compile("(?<=facing=)(north|east|south|west)");

    public static Blueprint build(Type type,Facing entrance){
        int w=switch(type){case MARKET,TOWN_HALL->32;default->16;};
        int d=type==Type.FARM?32:16;
        var m=new Module(w,d);
        switch(type){
            case FARM->farm(m);
            case MARKET->market(m);
            case TOWN_HALL->townHall(m);
            default->{
                Style s=switch(type){
                    case GUARDHOUSE,PRISON,BARRACKS->STONE;
                    case BATH->SPA; case SCHOOL,SHRINE->CIVIC;
                    case WORKSHOP,WAREHOUSE,SHOP->RED;
                    default->TIMBER;
                };
                int levels=switch(type){case WAREHOUSE,SHRINE->1;default->2;};
                shell(m,2,2,13,13,levels,s,m.w/2-1,true);
                interior(m,type,2,2,13,13,levels);
                frontage(m,type);
            }
        }
        return m.finish(entrance);
    }

    private static final class Module {
        final int w,d; final Map<Pos,String> blocks=new LinkedHashMap<>(); final List<Entrance> doors=new ArrayList<>();
        Module(int w,int d){this.w=w;this.d=d;}
        void p(int x,int y,int z,String block){
            if(x<0||x>=w||z<0||z>=d||y<0)throw new IllegalArgumentException("Out of module: "+new Pos(x,y,z));
            blocks.put(new Pos(x,y,z),"minecraft:"+block);
        }
        void fill(int x0,int y0,int z0,int x1,int y1,int z1,String b){
            for(int x=x0;x<=x1;x++)for(int y=y0;y<=y1;y++)for(int z=z0;z<=z1;z++)p(x,y,z,b);
        }
        void door(int x,int z,boolean right){
            String properties="facing=north,hinge="+(right?"right":"left")+",open=false,powered=false,half=";
            p(x,1,z,"spruce_door["+properties+"lower]");p(x,2,z,"spruce_door["+properties+"upper]");
            doors.add(new Entrance(new Pos(x,1,z),new Pos(x,1,0),Facing.NORTH));
            fill(x,0,0,x,0,z-1,"stone_bricks");
            if(z>0){fill(x,1,0,x,2,z-1,"air");}
        }
        Blueprint finish(Facing f){
            int rw=f.ordinal()%2==0?w:d,rd=f.ordinal()%2==0?d:w;
            var cells=blocks.entrySet().stream().map(e->new Cell(rotate(e.getKey(),f),rotate(e.getValue(),f)))
                .sorted(Comparator.comparingInt((Cell c)->c.pos.y).thenComparingInt(c->c.pos.z).thenComparingInt(c->c.pos.x)).toList();
            var access=doors.stream().map(e->new Entrance(rotate(e.lowerDoor,f),rotate(e.approach,f),f)).toList();
            return new Blueprint(rw,rd,1+cells.stream().mapToInt(c->c.pos.y).max().orElse(0),cells,access);
        }
        Pos rotate(Pos p,Facing f){return switch(f){
            case NORTH->p;
            case EAST->new Pos(d-1-p.z,p.y,p.x);
            case SOUTH->new Pos(w-1-p.x,p.y,d-1-p.z);
            case WEST->new Pos(p.z,p.y,w-1-p.x);
        };}
        String rotate(String b,Facing f){
            Matcher matcher=DIRECTION.matcher(b);
            String out=matcher.replaceAll(m->Facing.valueOf(m.group().toUpperCase(java.util.Locale.ROOT)).rotate(f).key());
            if(f.ordinal()%2!=0){
                if(out.contains("axis=x"))out=out.replace("axis=x","axis=z");
                else if(out.contains("axis=z"))out=out.replace("axis=z","axis=x");
            }
            return out;
        }
    }

    private static void shell(Module m,int x0,int z0,int x1,int z1,int levels,Style s,int door,boolean connect){
        int top=levels*4, span=x1-x0+1;
        m.fill(x0,0,z0,x1,0,z1,s.floor);
        m.fill(x0+1,1,z0+1,x1-1,top,z1-1,"air");
        for(int y=1;y<=top;y++)for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++){
            if(x!=x0&&x!=x1&&z!=z0&&z!=z1)continue;
            boolean corner=(x==x0||x==x1)&&(z==z0||z==z1);
            boolean side=x==x0||x==x1; int i=side?z-z0:x-x0;
            boolean pilaster=i%4==0||corner;
            int story=(y-1)%4;
            String id=story==3?s.sill:pilaster?s.beam+(s.beam.endsWith("log")?"[axis=y]":""):y==1?s.foot:s.infill;
            if(story==1&&!pilaster&&i%4==2)id=s.fortified?"iron_bars":s.glass;
            if(story==2&&!pilaster&&i%4==2&&!s.fortified)id=s.glass;
            m.p(x,y,z,id);
        }
        if(connect){
            m.door(door,z0,false);
            // Roofed porch and contrasting door columns, with an open two-block walking route.
            for(int x: new int[]{door-1,door+1}){
                m.p(x,1,z0-1,s.foot);m.p(x,2,z0-1,s.beam);
                m.p(x,2,z0-1,"lantern[hanging=true]");
            }
            m.fill(door-1,3,z0-1,door+1,3,z0-1,s.roof+"_slab[type=bottom]");
            m.p(door,3,z0,"chiseled_stone_bricks");
        }
        if(levels>1){
            m.fill(x0+1,4,z0+1,x1-1,4,z1-1,s.floor);
            // One flight rising towards the rear, with open headroom on the two upper treads.
            int sx=x1-2;
            for(int j=0;j<4;j++){
                int z=z1-5+j;
                m.fill(sx,1,z,sx,1+j,z,s.floor);
                m.p(sx,1+j,z,"spruce_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]");
                if(j>=1&&j<3)m.fill(sx,2+j,z,sx,4,z,"air");
                if(j==3)m.p(sx,5,z,"air");
            }
            m.p(sx,5,z1-1,"air");
        }
        // Deep pitched gable with alternating ridge trim; front/rear infill is structural, not a solid box.
        for(int x=x0-1;x<=x1+1;x++){
            int rise=Math.min(x-(x0-1),x1+1-x);
            int roofY=top+rise+1;
            String r=s.roof+"_stairs[facing="+(x<x0+span/2?"east":"west")+",half=bottom,shape=straight,waterlogged=false]";
            if(x==x0+span/2-1||x==x0+span/2)r=s.roof+"_slab[type=top]";
            m.fill(x,roofY,z0-1,x,roofY,z1+1,r);
            if(x>=x0&&x<=x1)for(int y=top+1;y<roofY;y++){
                String block=(x==x0+span/2-1||x==x0+span/2)?s.beam:s.infill;
                m.p(x,y,z0,block);m.p(x,y,z1,block);
            }
        }
        m.p(door+1,1,z0+2,"lantern");
        m.p(x0+2,1,z1-2,"lantern");
        if(levels>1){m.p(x0+2,5,z0+2,"lantern");m.p(x1-3,5,z1-2,"lantern");}
    }

    private static void frontage(Module m,Type type){
        switch(type){
            case SHOP->{
                // Striped merchant canopy, clear doorway and two supports.
                for(int x=4;x<=10;x++)for(int z=0;z<=1;z++)m.p(x,3,z,x%2==0?"red_wool":"white_wool");
                for(int x:new int[]{4,10})m.fill(x,1,0,x,2,0,"stripped_spruce_log[axis=y]");
                m.p(4,1,1,"barrel");m.p(10,1,1,"barrel");
            }
            case INN,BATH,WORKSHOP->{
                int x=type==Type.WORKSHOP?10:4;
                String shaft=type==Type.BATH?"stone_bricks":"bricks";
                for(int y=7;y<=13;y++)m.p(x,y,12,shaft);
                m.p(x,14,12,"brick_slab[type=bottom]");
                if(type==Type.INN){m.p(5,1,1,"barrel");m.p(9,1,1,"flower_pot");}
            }
            case GUARDHOUSE,PRISON,BARRACKS->{
                // Low flanking stone watch piers surround the entrance rather than replacing it.
                for(int x:new int[]{4,10}){
                    m.fill(x,1,1,x,4,1,"stone_bricks");
                    m.p(x,5,1,"chiseled_stone_bricks");
                    m.p(x,6,1,"lantern");
                }
                if(type==Type.PRISON)for(int x:new int[]{5,9}) m.fill(x,5,2,x,7,2,"iron_bars");
            }
            case WAREHOUSE->{
                m.fill(4,0,1,5,0,1,"oak_planks");m.fill(9,0,1,10,0,1,"oak_planks");
                m.p(4,1,1,"barrel");m.p(9,1,1,"hay_block");
            }
            case SCHOOL,SHRINE->{
                m.p(4,1,1,"chiseled_stone_bricks");m.p(10,1,1,"chiseled_stone_bricks");
                m.p(4,2,1,"lantern");m.p(10,2,1,"lantern");
                if(type==Type.SHRINE){
                    m.fill(7,5,3,8,8,3,"smooth_sandstone");
                    m.fill(6,9,2,9,9,4,"dark_prismarine_slab[type=top]");
                    m.p(7,8,2,"bell[facing=north,attachment=ceiling,powered=false]");
                }
            }
            default->{}
        }
    }

    private static void townHall(Module m){
        shell(m,3,2,14,13,2,CIVIC,8,true);
        shell(m,17,2,28,13,2,CIVIC,23,true);
        interior(m,Type.TOWN_HALL,3,2,14,13,2);
        interior(m,Type.TOWN_HALL,17,2,28,13,2);
        m.fill(15,0,1,16,0,13,"polished_andesite");
        m.fill(15,5,6,16,5,9,"stone_bricks");
        m.fill(15,8,6,16,8,9,"dark_prismarine_slab[type=top]");
        for(int x:new int[]{14,17})m.fill(x,5,7,x,6,8,"air");
        for(int x:new int[]{12,19}){
            m.p(x,1,0,"polished_andesite");m.p(x,2,0,"lantern");
        }
    }

    private static void farm(Module m){
        shell(m,2,2,13,12,1,TIMBER,7,true);
        interior(m,Type.WAREHOUSE,2,2,13,12,1);
        m.fill(2,0,15,13,0,28,"farmland[moisture=7]");
        String[] crops={"wheat[age=7]","carrots[age=7]","potatoes[age=7]","beetroots[age=3]"};
        for(int x=2;x<=13;x++)for(int z=15;z<=28;z++){
            if(x==4||x==10){m.p(x,0,z,"water[level=0]");continue;}
            if(x==7||x==8){m.p(x,0,z,"coarse_dirt");continue;}
            m.p(x,1,z,crops[(x/2)%4]);
        }
        for(int z=14;z<=29;z++){
            m.p(1,1,z,"spruce_fence");m.p(14,1,z,"spruce_fence");
        }
        for(int x=1;x<=14;x++)if(x!=7&&x!=8)m.p(x,1,29,"spruce_fence");
        m.fill(7,0,13,8,0,29,"coarse_dirt");
        m.fill(7,1,13,8,2,29,"air"); // Back gardening passage.
        m.p(6,1,29,"hay_block");m.p(9,1,29,"composter[level=0]");
    }

    private static void market(Module m){
        m.fill(1,0,0,30,0,14,"stone_bricks");
        m.fill(1,1,0,30,3,14,"air");
        m.fill(13,0,0,18,0,14,"polished_andesite");
        for(int x:new int[]{3,9,20,26})for(int z:new int[]{3,9}){
            String c=(x+z)%3==0?"red_wool":x<16?"white_wool":"green_wool";
            m.fill(x,4,z,x+3,4,z+4,c);
            m.fill(x+1,4,z,x+1,4,z+4,"yellow_wool");
            m.fill(x,4,z,x+3,4,z,"spruce_slab[type=top]");
            for(int xx:new int[]{x,x+3})for(int zz:new int[]{z,z+3})m.fill(xx,1,zz,xx,3,zz,"stripped_spruce_log[axis=y]");
            m.fill(x+1,1,z+1,x+2,1,z+1,"barrel[facing=north,open=false]");
            m.p(x+1,2,z+1,"lantern");m.p(x+2,2,z+1,"flower_pot");
            m.p(x+1,1,z+3,"hay_block");m.p(x+2,1,z+3,"crafting_table");
        }
        // Open civic arch; entrance cell is the clear walk-through, not a fabricated door.
        for(int x:new int[]{13,18})m.fill(x,1,2,x,4,2,"stone_bricks");
        m.fill(13,4,2,18,4,2,"stone_bricks");
        m.p(15,3,2,"lantern[hanging=true]");
        m.doors.add(new Entrance(new Pos(15,1,2),new Pos(15,1,0),Facing.NORTH));
    }

    private static void bed(Module m,int x,int y,int z,String dye){
        m.p(x,y,z,dye+"_bed[facing=south,part=foot,occupied=false]");
        m.p(x,y,z+1,dye+"_bed[facing=south,part=head,occupied=false]");
    }
    private static void interior(Module m,Type type,int x0,int z0,int x1,int z1,int levels){
        int x=x0+2,z=z0+3,rear=z1-2;
        switch(type){
            case HOUSE->{bed(m,x,5,rear,"red");m.p(x+1,5,rear,"barrel");m.p(x,1,z,"crafting_table");m.p(x+2,1,z,"furnace[facing=north,lit=false]");m.fill(x,1,rear,x+2,1,rear,"spruce_slab[type=top]");}
            case INN->{m.fill(x,1,rear,x+4,1,rear,"barrel");m.fill(x,1,z,x+3,1,z,"spruce_slab[type=top]");
                for(int j:new int[]{0,3,6}){bed(m,x+j,5,rear,"yellow");m.p(x+j,5,z,"barrel");}}
            case SHOP->{m.fill(x,1,z+1,x+4,1,z+1,"barrel");m.p(x,2,z+1,"flower_pot");
                m.fill(x,1,rear,x+4,2,rear,"bookshelf");bed(m,x,5,rear,"green");}
            case TOWN_HALL->{m.fill(x,1,rear,x+5,1,rear,"polished_andesite");m.p(x+2,2,rear,"lectern[facing=north,has_book=false,powered=false]");m.fill(x,5,z+1,x+5,5,z+1,"bookshelf");}
            case GUARDHOUSE,BARRACKS->{m.fill(x,1,rear,x+4,1,rear,"barrel");m.p(x,1,z,"smithing_table");m.p(x+2,1,z,"grindstone[face=floor,facing=north]");
                for(int j:new int[]{0,2,4})bed(m,x+j,5,rear,type==Type.BARRACKS?"gray":"blue");}
            case PRISON->{for(int j:new int[]{0,3,6}){
                m.fill(x+j,1,rear-1,x+j,3,rear+1,"iron_bars");
                m.p(x+j+1,1,rear,"gray_carpet");}
                m.fill(x,5,rear,x+4,5,rear,"barrel");m.p(x,1,z,"lectern");}
            case WORKSHOP->{m.p(x,1,rear,"smithing_table");m.p(x+2,1,rear,"anvil[facing=east]");m.p(x+4,1,rear,"blast_furnace[facing=north,lit=false]");m.p(x,1,z,"stonecutter[facing=north]");m.fill(x,5,rear,x+4,5,rear,"barrel");
                m.fill(x+4,2,rear,x+4,5,rear,"bricks");}
            case WAREHOUSE->{m.fill(x,1,rear,x+4,2,rear,"barrel");m.fill(x,1,z,x,2,z+2,"hay_block");m.p(x+2,1,z,"crafting_table");}
            case SCHOOL->{for(int j:new int[]{0,2,4}){m.p(x+j,1,z,"oak_stairs[facing=south]");m.p(x+j,1,z+1,"oak_slab[type=top]");}
                m.fill(x,1,rear,x+5,2,rear,"bookshelf");m.p(x+2,1,rear-2,"lectern");m.fill(x,5,rear,x+5,6,rear,"bookshelf");}
            case BATH->{m.fill(x,1,z+2,x+5,1,rear,"polished_diorite");m.fill(x+1,1,z+3,x+4,1,rear-1,"water[level=0]");
                m.p(x+2,1,z+2,"spruce_stairs[facing=south,waterlogged=false]");m.fill(x,5,rear,x+4,5,rear,"oak_stairs[facing=north]");}
            case SHRINE->{m.fill(x,1,rear,x+5,1,rear+1,"smooth_quartz");m.p(x+3,2,rear,"chiseled_quartz_block");m.p(x+3,3,rear,"lantern");m.p(x,2,rear,"candle[candles=2,lit=true,waterlogged=false]");m.p(x+5,2,rear,"candle[candles=2,lit=true,waterlogged=false]");}
            default->{}
        }
    }
}

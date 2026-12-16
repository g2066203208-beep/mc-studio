package dev.realwalkers.territory;

import java.util.*;
import java.util.regex.Pattern;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** Side-effect-free vanilla building modules. North is front; all coordinates are local. */
public final class MedievalHousingBlueprints {
    public enum Variant { ROW_HOUSE, COTTAGE, WORK_YARD, MERCHANT_TOWNHOUSE }
    private record Style(String foot,String frame,String wall,String roof,String trim,String floor){}
    private static final Style ROW=new Style("cobblestone","stripped_oak_log","white_terracotta","dark_oak","spruce","spruce_planks");
    private static final Style LOW=new Style("mossy_cobblestone","stripped_spruce_log","packed_mud","spruce","oak","oak_planks");
    private static final Style WORK=new Style("andesite","stripped_dark_oak_log","mud_bricks","dark_oak","spruce","spruce_planks");
    private static final Style MERCHANT=new Style("stone_bricks","stripped_dark_oak_log","light_gray_terracotta","dark_prismarine","spruce","dark_oak_planks");
    private static final Pattern FACING=Pattern.compile("(?<=facing=)(north|east|south|west)");
    private MedievalHousingBlueprints(){}
    public static Blueprint build(Variant variant,Facing facing,long seed){
        var m=new M(variant==Variant.MERCHANT_TOWNHOUSE?32:16,16,seed);
        switch(variant){
            case ROW_HOUSE->row(m);
            case COTTAGE->cottage(m);
            case WORK_YARD->work(m);
            case MERCHANT_TOWNHOUSE->merchant(m);
        }
        return m.finish(facing);
    }
    private static void row(M m){
        m.shell(3,2,11,10,2,ROW);
        m.door(7,2,ROW.trim,true);m.dormer(7,2,2,ROW);
        m.chimney(10,8,11,ROW);
        m.p(4,1,8,"furnace[facing=east]");m.p(9,1,7,"crafting_table");
        m.bed(4,5,5);m.p(9,5,8,"bookshelf");
        m.steps(9,9,ROW.trim);
        m.path(7,11,14,"gravel");m.fill(4,0,12,10,0,14,"coarse_dirt");
        m.path(7,11,14,"gravel");
        m.p(4,1,13,"composter");m.p(10,1,13,"barrel[facing=up]");
        for(int z=11;z<=14;z++)for(int x:new int[]{3,11})m.p(x,1,z,"oak_fence");
        m.p(10,1,1,"lantern");
    }
    private static void cottage(M m){
        m.shell(2,3,12,10,1,LOW);
        m.door(6,3,LOW.trim,true);
        m.chimney(10,8,8,LOW);
        m.bed(3,1,7);m.p(10,1,5,"furnace[facing=west]");m.p(8,1,8,"barrel[facing=up]");
        m.p(6,1,8,"oak_fence");m.p(6,2,8,"oak_pressure_plate");
        m.fill(3,0,12,11,0,14,"coarse_dirt");m.path(6,11,14,"gravel");
        m.p(3,1,12,"poppy");m.p(4,1,12,"dandelion");m.p(10,1,13,"composter");
        for(int x=3;x<=11;x++)if(x!=6)m.p(x,1,15,"oak_fence");
    }
    private static void work(M m){
        m.shell(2,2,8,12,2,WORK);
        m.shell(8,7,13,12,1,LOW);
        m.door(5,2,WORK.trim,true);
        m.door(11,7,LOW.trim,false);m.path(11,2,6,"gravel");
        m.p(8,1,9,"air");m.p(8,2,9,"air");
        m.fill(9,0,2,13,0,6,"coarse_dirt");m.path(11,0,6,"gravel");
        m.p(10,1,3,"barrel[facing=up]");m.p(13,1,5,"cauldron");
        m.p(12,1,10,"smithing_table");m.p(10,1,11,"furnace[facing=north]");
        m.p(3,1,9,"crafting_table");m.bed(3,5,5);m.steps(6,9,WORK.trim);
        m.chimney(12,11,8,WORK);m.dormer(5,2,2,WORK);
    }
    private static void merchant(M m){
        m.shell(3,3,13,12,2,MERCHANT);
        m.shell(19,3,28,10,2,WORK);
        m.door(8,3,MERCHANT.trim,true);m.door(23,3,WORK.trim,true);
        m.fill(14,0,1,18,0,13,"stone_bricks");m.path(16,0,14,"andesite");
        for(int z:new int[]{2,11})for(int x:new int[]{14,18}){
            m.p(x,1,z,"stone_brick_wall");m.p(x,2,z,"lantern");
        }
        m.p(16,1,8,"cauldron");m.p(15,1,10,"azalea");m.p(17,1,10,"flowering_azalea");
        for(int y=1;y<=2;y++){m.p(13,y,6,"air");m.p(19,y,6,"air");}
        m.fill(12,0,6,20,0,6,"polished_andesite");
        m.p(6,1,7,"lectern[facing=east]");m.p(10,1,8,"barrel[facing=up]");
        m.p(22,1,8,"loom[facing=north]");m.p(25,1,7,"crafting_table");
        m.p(4,5,7,"bookshelf");m.p(26,5,6,"cartography_table");
        m.bed(5,5,9);m.bed(21,5,7);
        m.steps(11,10,MERCHANT.trim);m.steps(26,8,WORK.trim);
        m.chimney(11,9,13,MERCHANT);m.chimney(26,8,11,WORK);
        m.dormer(8,3,2,MERCHANT);m.dormer(23,3,2,WORK);
    }
    private static final class M {
        final int w,d;final long seed;final Map<Pos,String> b=new HashMap<>();final List<Entrance> doors=new ArrayList<>();
        M(int w,int d,long seed){this.w=w;this.d=d;this.seed=seed;}
        void p(int x,int y,int z,String s){
            if(x<0||x>=w||z<0||z>=d||y<0)throw new IllegalArgumentException("out of housing module "+x+","+y+","+z);
            b.put(new Pos(x,y,z),"minecraft:"+s);
        }
        void fill(int x0,int y0,int z0,int x1,int y1,int z1,String s){
            for(int x=x0;x<=x1;x++)for(int y=y0;y<=y1;y++)for(int z=z0;z<=z1;z++)p(x,y,z,s);
        }
        void path(int x,int z0,int z1,String floor){fill(x,0,z0,x,0,z1,floor);}
        void door(int x,int z,String wood,boolean primary){
            String s=wood+"_door[facing=north,hinge=left,open=false,powered=false,half=";
            p(x,1,z,s+"lower]");p(x,2,z,s+"upper]");
            if(primary){path(x,0,z-1,"stone_bricks");fill(x,1,0,x,2,z-1,"air");
                doors.add(new Entrance(new Pos(x,1,z),new Pos(x,1,0),Facing.NORTH));}
            // Finished threshold and clear first two interior cells.
            p(x,0,z,"stone_bricks");fill(x,1,z+1,x,2,z+2,"air");
        }
        void shell(int x0,int z0,int x1,int z1,int storeys,Style s){
            int top=storeys*4, ridge=(x0+x1)/2;
            fill(x0,0,z0,x1,0,z1,s.floor);
            if(storeys==2)fill(x0+1,4,z0+1,x1-1,4,z1-1,s.floor);
            for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++)if(x==x0||x==x1||z==z0||z==z1){
                int along=z==z0||z==z1?x-x0:z-z0;
                boolean upright=(x==x0||x==x1)&&(z==z0||z==z1)||along%4==0;
                for(int y=1;y<=top;y++){
                    String material=y==1?s.foot:upright?s.frame+"[axis=y]":y%4==0?s.trim+"_planks":
                        y%4==2&&along%4==2?"glass":s.wall;
                    if(y==1&&Math.floorMod(x*71L+z*39L+seed,9)==0)material="mossy_cobblestone";
                    p(x,y,z,material);
                }
            }
            for(int x=x0-1;x<=x1+1;x++){
                int rise=Math.max(0,Math.min(x-x0+1,x1+1-x));
                int y=top+rise;
                for(int z=z0-1;z<=z1+1;z++){
                    String roof=x==ridge?s.trim+"_slab[type=bottom]":s.roof+"_stairs[facing="+(x<ridge?"east":"west")+",half=bottom,shape=straight]";
                    p(x,y,z,roof);
                }
                if(x>=x0&&x<=x1&&y>top+1)for(int z:new int[]{z0,z1})fill(x,top+1,z,x,y-1,z,s.wall);
            }
        }
        void dormer(int x,int z,int levels,Style s){
            int y=levels*4+2;
            for(int u=-1;u<=1;u++){
                p(x+u,y,z-1,u==0?"glass":s.frame+"[axis=y]");
                p(x+u,y+1,z-1,s.trim+"_slab[type=bottom]");
            }
        }
        void chimney(int x,int z,int last,Style s){
            int roof=b.keySet().stream().filter(p->p.x()==x&&p.z()==z).mapToInt(Pos::y).max().orElse(last);
            int start=Math.max(2,Math.min(last,roof)-2);
            for(int y=start;y<=Math.max(last,roof)+2;y++)p(x,y,z,y%4==0?"stone_bricks":"bricks");
            p(x,Math.max(last,roof)+3,z,"brick_wall");
        }
        void steps(int x,int z,String wood){
            for(int i=0;i<4;i++){
                p(x,i+1,z-i,wood+"_stairs[facing=north,half=bottom,shape=straight]");
                p(x,i+2,z-i,"air");p(x,i+3,z-i,"air");
            }
        }
        void bed(int x,int y,int z){
            p(x,y,z,"red_bed[facing=north,part=foot,occupied=false]");
            p(x,y,z-1,"red_bed[facing=north,part=head,occupied=false]");
        }
        Pos rotate(Pos p,Facing f){return switch(f){
            case NORTH->p;case EAST->new Pos(d-1-p.z(),p.y(),p.x());
            case SOUTH->new Pos(w-1-p.x(),p.y(),d-1-p.z());case WEST->new Pos(p.z(),p.y(),w-1-p.x());
        };}
        String rotate(String id,Facing f){
            String s=FACING.matcher(id).replaceAll(x->Facing.valueOf(x.group().toUpperCase(Locale.ROOT)).rotate(f).key());
            if(f.ordinal()%2==1){
                if(s.contains("axis=x"))s=s.replace("axis=x","axis=z");
                else if(s.contains("axis=z"))s=s.replace("axis=z","axis=x");
            }
            return s;
        }
        Blueprint finish(Facing f){
            var cells=b.entrySet().stream().map(e->new Cell(rotate(e.getKey(),f),rotate(e.getValue(),f)))
                .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
            var exits=doors.stream().map(e->new Entrance(rotate(e.lowerDoor(),f),rotate(e.approach(),f),f)).toList();
            return new Blueprint(f.ordinal()%2==0?w:d,f.ordinal()%2==0?d:w,
                1+cells.stream().mapToInt(c->c.pos().y()).max().orElse(0),cells,exits);
        }
    }
}

package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

/** Same clear two-wing plan, distinct original Minecraft materials per home faction. */
public final class CivicHallDesign {
 private record Palette(String wall,String roof,String pane,String timber){}
 private static final Map<String,Palette> SIX=Map.of(
  "villager",new Palette("smooth_sandstone","dark_prismarine","light_blue_stained_glass","stripped_dark_oak_log"),
  "mechanical",new Palette("tuff_bricks","deepslate_tiles","gray_stained_glass","stripped_spruce_log"),
  "arcane",new Palette("purpur_block","end_stone_bricks","purple_stained_glass","stripped_warped_stem"),
  "undead",new Palette("bone_block","polished_blackstone_bricks","lime_stained_glass","stripped_dark_oak_log"),
  "illager",new Palette("deepslate_bricks","dark_oak","red_stained_glass","stripped_spruce_log"),
  "angel",new Palette("quartz_bricks","quartz","yellow_stained_glass","stripped_birch_log"));
 public static Blueprint plan(String patron,Facing facing){
  var base=VillageCapitalBlueprints.build(Type.TOWN_HALL,facing);var theme=SIX.get(patron);
  if(theme==null||patron.equals("villager"))return base;
  return new Blueprint(base.width(),base.depth(),base.height(),
   base.cells().stream().map(v->new Cell(v.pos(),color(v.blockState(),theme))).toList(),base.entrances());
 }
 /** Narrower public hall for districts that cannot reserve two level frontage parcels. */
 public static Blueprint compact(String patron,Facing facing){
  var plan=new LinkedHashMap<Pos,String>();
  for(int z=0;z<=12;z++)for(int x=2;x<=13;x++){
   boolean side=x==2||x==13,front=z==2,back=z==12;
   if(z<2&&x!=7&&x!=8)continue;
   plan.put(new Pos(x,0,z),z<2?"stone_bricks":"polished_andesite");
   if(z<2){for(int y=1;y<=2;y++)plan.put(new Pos(x,y,z),"air");continue;}
   for(int y=1;y<=4;y++){
    boolean facade=side||front||back,post=(front||back)&&(x==2||x==6||x==9||x==13)||side&&(z==6||z==9);
    boolean window=y>=2&&y<=3&&(side&&(z==4||z==8||z==10)||(front||back)&&(x==4||x==11));
    String b=!facade?"air":y==1?"polished_andesite":post?"stripped_dark_oak_log[axis=y]":window?"light_blue_stained_glass":"smooth_sandstone";
    plan.put(new Pos(x,y,z),b);
   }
  }
  for(int x=1;x<=14;x++)for(int z=1;z<=13;z++){
   int tier=Math.min(2,Math.min(x-1,14-x));
   plan.put(new Pos(x,5+tier,z),"dark_prismarine");
   // Solid interior ceiling connects the stepped eaves without roof gaps.
   if(tier>0&&z>=2&&z<=12)plan.put(new Pos(x,5,z),"dark_prismarine");
  }
  for(int x:new int[]{7,8})for(int y=1;y<=2;y++)
   plan.put(new Pos(x,y,2),"spruce_door[facing=north,hinge="+(x==7?"left":"right")+",open=false,powered=false,half="+(y==1?"lower":"upper")+"]");
  for(int x:new int[]{5,10}){
   plan.put(new Pos(x,1,8),"lectern[facing=north,has_book=false,powered=false]");
   plan.put(new Pos(x,1,9),"spruce_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]");
   plan.put(new Pos(x,4,6),"lantern[hanging=true,waterlogged=false]");
  }
  for(int x:new int[]{3,4,11,12})for(int y=1;y<=2;y++)plan.put(new Pos(x,y,11),"bookshelf");
  var palette=SIX.get(patron);
  var cells=plan.entrySet().stream().map(e->{
   String b="minecraft:"+e.getValue();if(palette!=null&&!patron.equals("villager"))b=color(b,palette);
   if(b.contains("facing=north"))b=b.replace("facing=north","facing="+Facing.NORTH.rotate(facing).key());
   else if(b.contains("facing=south"))b=b.replace("facing=south","facing="+Facing.SOUTH.rotate(facing).key());
   return new Cell(turn(e.getKey(),facing),b);
  }).sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
  var entries=List.of(7,8).stream().map(x->new Entrance(turn(new Pos(x,1,2),facing),turn(new Pos(x,1,0),facing),facing)).toList();
  return new Blueprint(16,16,8,cells,entries);
 }
 private static Pos turn(Pos p,Facing f){return switch(f){
  case NORTH->p;case EAST->new Pos(15-p.z(),p.y(),p.x());
  case SOUTH->new Pos(15-p.x(),p.y(),15-p.z());case WEST->new Pos(p.z(),p.y(),15-p.x());
 };}
 private static String color(String input,Palette p){
  int i=input.indexOf('[');String suffix=i<0?"":input.substring(i);String key=input.substring("minecraft:".length(),i<0?input.length():i);
  key=switch(key){
   case "smooth_sandstone"->p.wall;
   case "dark_prismarine_slab"->switch(p.roof){case "deepslate_tiles"->"deepslate_tile_slab";case "end_stone_bricks"->"end_stone_brick_slab";case "polished_blackstone_bricks"->"polished_blackstone_brick_slab";default->p.roof+"_slab";};
   case "dark_prismarine_stairs"->switch(p.roof){case "deepslate_tiles"->"deepslate_tile_stairs";case "end_stone_bricks"->"end_stone_brick_stairs";case "polished_blackstone_bricks"->"polished_blackstone_brick_stairs";default->p.roof+"_stairs";};
   case "dark_prismarine"->switch(p.roof){case "dark_oak"->"dark_oak_planks";case "quartz"->"quartz_block";default->p.roof;};
   case "light_blue_stained_glass"->p.pane;
   case "light_blue_stained_glass_pane"->p.pane+"_pane";
   case "stripped_dark_oak_log"->p.timber;
   default->key;
  };
  return "minecraft:"+key+suffix;
 }
 public static List<Pos> counters(Blueprint plan){return plan.cells().stream().filter(v->v.blockState().startsWith("minecraft:lectern")).map(Cell::pos).toList();}
 private CivicHallDesign(){}
}

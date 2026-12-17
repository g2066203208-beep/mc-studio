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

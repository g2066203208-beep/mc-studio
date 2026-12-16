package dev.realwalkers.territory;
import java.util.*;
import java.util.regex.Pattern;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;
/** Vanilla state architectural landmarks. Front north, local y=0 on a prepared grade. */
public final class CapitalCarriageLandmarks {
 public enum Kind { CLOCKTOWER, CHURCH }
 private static final Pattern DIR=Pattern.compile("(?<=facing=)(north|south|east|west)");
 private CapitalCarriageLandmarks(){}
 public static Blueprint build(Kind kind,Facing face){
  Objects.requireNonNull(kind); Objects.requireNonNull(face);
  var p=new Lot(16,kind==Kind.CHURCH?32:16);
  if(kind==Kind.CHURCH)church(p);else tower(p);
  return p.finish(face);
 }
 /** A narrow four-floor merchant house with two fixed, compatible elevation palettes. */
 public static Blueprint tallHouse(Facing face,long variant){
  var p=new Lot(16,16);boolean light=(variant&1)==0;
  String frame=light?"stripped_spruce_log[axis=y]":"stripped_dark_oak_log[axis=y]";
  String panel=light?"white_terracotta":"yellow_terracotta", roof=light?"dark_oak":"spruce";
  p.fill(2,0,2,13,0,14,"spruce_planks");
  p.fill(6,0,0,8,0,3,"polished_andesite");
  for(int y=1;y<=15;y++){
   int x0=y<=4?3:2,x1=y<=8?12:13,z0=y<=4?3:2;
   for(int x=x0;x<=x1;x++)for(int z=z0;z<=13;z++){
    if(x!=x0&&x!=x1&&z!=z0&&z!=13)continue;
    int u=z==z0||z==13?x:z;
    String s=y<=2?"cobblestone":y%4==0?"spruce_planks":
       u%3==0||x==x0&&z==z0||x==x1&&z==13?frame:
       (y%4==2||y%4==3)&&u%3==1?"glass":panel;
    p.at(x,y,z,s);
   }
  }
  for(int f=1;f<=3;f++)for(int x=3;x<=12;x++)for(int z=3;z<=12;z++)
   if(x!=11||z!=10)p.at(x,f*4,z,"spruce_planks");
  p.fill(12,1,10,12,14,10,frame);
  for(int y=1;y<=14;y++)p.at(11,y,10,"ladder[facing=west,waterlogged=false]");
  for(int y=1;y<=13;y+=4){p.at(5,y,10,"barrel[facing=up]");p.at(8,y,10,"crafting_table");}
  p.door(7,3,"spruce");
  p.at(7,3,1,"lantern[hanging=true]");p.at(7,4,1,"spruce_slab[type=bottom]");
  for(int x=1;x<=14;x++){
   int h=Math.min(x-1,14-x);
   for(int z=1;z<=14;z++)p.at(x,16+h,z,x==7||x==8?roof+"_slab[type=top]":stairs(roof,x<7?Facing.EAST:Facing.WEST));
   for(int z:new int[]{2,13})for(int y=16;y<16+h;y++)p.at(x,y,z,x==7||x==8?frame:panel);
  }
  p.fill(11,13,11,11,21,11,"bricks");p.at(11,22,11,"brick_wall");
  for(int y=16;y<=18;y++)p.at(8,y,2,"glass");
  return p.finish(face);
 }
 /** Golden Wheat: vaulted bakery wing, counter shopfront and furnished storage loft. */
 public static Blueprint goldenWheat(Facing face){
  var p=new Lot(16,16);
  p.fill(1,0,1,14,0,14,"bricks");p.fill(6,0,0,9,0,8,"polished_andesite");
  p.fill(3,0,4,12,0,13,"spruce_planks");
  for(int y=1;y<=8;y++)for(int x=3;x<=12;x++)for(int z=4;z<=13;z++){
   if(x!=3&&x!=12&&z!=4&&z!=13)continue;
   String mat=y==1?"stone_bricks":y==4||y==8?"spruce_planks":
      x%4==0&&(z==4||z==13)||(x==3||x==12)&&z%4==0?"stripped_spruce_log[axis=y]":
      (y==2||y==6)&&(x==5||x==9||x==11)&&(z==4||z==13)?"yellow_stained_glass":"yellow_terracotta";
   p.at(x,y,z,mat);
  }
  p.door(7,4,"oak");
  for(int x=3;x<=12;x++){
   if(x!=7&&x!=5&&x!=10)p.at(x,3,3,(x%2==0?"yellow_wool":"white_wool"));
   p.at(x,4,3,"spruce_slab[type=bottom]");
  }
  // Ear-of-wheat sign in carved masonry and hay, with a contrasting, asymmetric storefront.
  for(int x=6;x<=8;x++)p.at(x,5,3,"chiseled_sandstone");
  p.at(7,6,3,"hay_block[axis=y]");p.at(7,5,2,"cut_sandstone_slab[type=top]");
  p.at(5,3,3,"lantern[hanging=true]");p.at(10,3,3,"lantern[hanging=true]");
  for(int x=2;x<=13;x++){
   int h=Math.min(x-2,13-x);
   for(int z=3;z<=14;z++)p.at(x,9+h,z,x==7||x==8?"dark_oak_slab[type=top]":stairs("dark_oak",x<7?Facing.EAST:Facing.WEST));
   for(int z:new int[]{4,13})for(int y=9;y<9+h;y++)p.at(x,y,z,x==7?"stripped_spruce_log[axis=y]":"white_terracotta");
  }
  // Brick baking alcove; smoked oven mouth and independent loading/service surface.
  for(int x=9;x<=11;x++){
   p.at(x,1,11,"smoker[facing=north,lit=false]");
   p.at(x,2,11,stairs("brick",Facing.NORTH));p.at(x,2,12,"bricks");p.at(x,3,12,"bricks");
  }
  p.fill(10,4,12,11,12,12,"bricks");p.at(10,13,12,"brick_wall");p.at(11,13,12,"brick_wall");
  p.pulpit(10,8);p.at(10,1,8,"barrel[facing=north]");p.at(9,1,8,"oak_slab[type=top]");
  p.at(11,1,8,"oak_slab[type=top]");p.at(11,2,8,"cake[bites=0]");
  p.at(4,1,8,"crafting_table");p.at(4,1,9,"barrel[facing=east]");
  for(int x=4;x<=11;x++)for(int z=7;z<=12;z++)if(x!=5||z!=11)p.at(x,5,z,"spruce_planks");
  p.fill(4,1,11,4,6,11,"stripped_spruce_log[axis=y]");
  for(int y=1;y<=6;y++)p.at(5,y,11,"ladder[facing=east,waterlogged=false]");
  p.at(4,6,8,"hay_block[axis=y]");p.at(4,6,9,"hay_block[axis=x]");p.at(6,6,8,"barrel[facing=south]");
  p.at(2,1,6,"barrel[facing=up]");p.at(2,1,7,"composter[level=0]");
  p.at(13,1,5,"hay_block[axis=y]");p.at(13,2,5,"hay_block[axis=x]");
  return p.finish(face);
 }
 /** One-chunk Gothic church; an alternate footprint, not a compression of the longer church. */
 public static Blueprint compactGothicChurch(Facing face){
  var p=new Lot(16,16);
  p.fill(1,0,1,14,0,14,"stone_bricks");
  p.fill(4,0,2,11,0,13,"polished_andesite");p.fill(7,0,0,9,0,13,"smooth_stone");
  for(int x=3;x<=12;x++)for(int z=2;z<=13;z++){
   if(x!=3&&x!=12&&z!=2&&z!=13)continue;
   for(int y=1;y<=13;y++){
    boolean quoin=(x==3||x==12)&&(z==2||z==13);
    p.at(x,y,z,quoin||y<=2||y==12?"stone_bricks":y==6?"polished_andesite":"calcite");
   }
  }
  for(int z:new int[]{5,8,11})for(int x:new int[]{3,12}){
   for(int y=4;y<=9;y++)p.at(x,y,z,y==4?"purple_stained_glass":y==6?"light_blue_stained_glass":"blue_stained_glass");
   p.at(x,10,z,"yellow_stained_glass");
   for(int u:new int[]{z-1,z+1}){
    p.at(x,10,u,stairs("stone_brick",u<z?Facing.SOUTH:Facing.NORTH));
   }
   p.at(x,11,z,"chiseled_stone_bricks");
  }
  for(int z:new int[]{4,7,10,13})for(boolean west:new boolean[]{true,false}){
   int outer=west?1:14, middle=west?2:13, wall=west?3:12;
   Facing inward=west?Facing.EAST:Facing.WEST;
   p.fill(outer,1,z,outer,6,z,"stone_bricks");p.at(outer,7,z,stairs("stone_brick",inward));
   // Hollow below the strut: a genuinely flying knee, not a second exterior wall.
   p.at(middle,7,z,stairs("stone_brick",inward));p.at(middle,8,z,"stone_brick_slab[type=bottom]");
   p.at(wall,8,z,"stone_bricks");p.at(wall,9,z,"chiseled_stone_bricks");
   p.at(outer,5,z==13?14:z-1,"stone_brick_slab[type=top]");
  }
  p.door(8,2,"dark_oak");
  for(int x:new int[]{6,10}){
   p.fill(x,1,1,x,4,1,"stone_bricks");p.at(x,5,1,stairs("stone_brick",x<8?Facing.EAST:Facing.WEST));
  }
  p.at(7,6,1,stairs("stone_brick",Facing.EAST));p.at(9,6,1,stairs("stone_brick",Facing.WEST));
  p.at(8,7,1,"chiseled_stone_bricks");p.at(8,3,2,"red_stained_glass");p.at(8,4,2,"blue_stained_glass");
  p.at(8,9,2,"yellow_stained_glass");p.at(7,9,2,"blue_stained_glass");p.at(9,9,2,"blue_stained_glass");
  p.at(8,8,2,"red_stained_glass");p.at(8,10,2,"red_stained_glass");
  for(int x=2;x<=13;x++){
   int h=Math.min(x-2,13-x);
   for(int z=1;z<=14;z++)p.at(x,14+h,z,x==7||x==8?"deepslate_tile_slab[type=top]":stairs("deepslate_tile",x<7?Facing.EAST:Facing.WEST));
   for(int z:new int[]{2,13})for(int y=14;y<14+h;y++)
    p.at(x,y,z,x==7||x==8?"polished_andesite":"calcite");
  }
  for(int z:new int[]{4,7,10})for(int x:new int[]{5,6,10,11})p.at(x,1,z,stairs("spruce",Facing.NORTH));
  for(int z:new int[]{5,9,12}){
   for(int x:new int[]{4,11}){p.fill(x,1,z,x,9,z,"polished_andesite");p.at(x,10,z,stairs("stone_brick",x<8?Facing.EAST:Facing.WEST));}
   for(int x:new int[]{5,10})p.at(x,11,z,stairs("stone_brick",x<8?Facing.EAST:Facing.WEST));
   for(int x=6;x<=9;x++)p.at(x,12,z,"stone_brick_slab[type=bottom]");
   p.at(8,11,z,"lantern[hanging=true]");
  }
  p.fill(6,1,12,10,1,12,"polished_andesite");p.pulpit(8,12);
  for(int y=4;y<=10;y++)p.at(8,y,13,y%3==0?"yellow_stained_glass":"purple_stained_glass");
  // Distinct front-left belfry, with four open vents and a bell hung under the pinnacle.
  for(int y=12;y<=22;y++)for(int x=3;x<=6;x++)for(int z=2;z<=5;z++)
   if(x==3||x==6||z==2||z==5)
    p.at(x,y,z,(x==3||x==6)&&(z==2||z==5)||y<=19||y==22?"stone_bricks":"iron_bars");
  p.fill(4,22,3,5,22,4,"stripped_spruce_log[axis=x]");p.at(4,21,3,"bell[attachment=ceiling,facing=north,powered=false]");
  for(int x:new int[]{3,6})for(int z:new int[]{2,5})p.at(x,23,z,"stone_brick_wall");
  p.fill(4,23,3,5,23,4,"deepslate_tiles");
  p.at(4,24,3,"deepslate_tile_wall");p.at(4,25,3,"lightning_rod[facing=up,powered=false,waterlogged=false]");
  return p.finish(face);
 }
 private static void tower(Lot p){
  p.fill(2,0,2,13,0,13,"stone_bricks");p.fill(7,0,0,9,0,7,"polished_andesite");
  for(int y=1;y<=25;y++)for(int x=3;x<=12;x++)for(int z=3;z<=12;z++){
   if(x!=3&&x!=12&&z!=3&&z!=12)continue;
   boolean corner=(x==3||x==12)&&(z==3||z==12);
   int mid=z==3||z==12?x:z;
   String n=y<4?"stone_bricks":corner||y==8||y==14||y==20||y==25?"polished_andesite":
    (y==6||y==11||y==12||y==17)&& (mid==7||mid==8)?"iron_bars":
    y>=22&&mid>=5&&mid<=10?"iron_bars":(y+mid)%11==0?"cracked_stone_bricks":"tuff_bricks";
   p.at(x,y,z,n);
  }
  p.door(7,3,"dark_oak");
  p.at(7,3,3,"chiseled_stone_bricks");p.at(6,4,2,"stone_brick_slab[type=bottom]");p.at(6,3,2,"lantern[hanging=true]");
  for(int y:new int[]{9,16,25}){
   for(int x=2;x<=13;x++)for(int z=2;z<=13;z++)
    if(x==2||x==13||z==2||z==13)p.at(x,y,z,"stone_brick_slab[type=top]");
  }
  // Working access is explicitly kept inside the masonry, with openings through each landing.
  for(int y=1;y<=24;y++)p.at(4,y,5,"ladder[facing=east,waterlogged=false]");
  for(int y:new int[]{6,12,18,24}){
   for(int x=4;x<=11;x++)for(int z=4;z<=11;z++)if(x!=4||z!=5)p.at(x,y,z,"spruce_planks");
  }
  // Clock face inset: round/octagonal stone rim, contrasting face and backed pixel hands on four elevations.
  for(int u=0;u<4;u++)for(int i=-2;i<=2;i++)for(int v=-2;v<=2;v++){
   if(Math.abs(i)==2&&Math.abs(v)==2)continue;
   boolean edge=Math.abs(i)==2||Math.abs(v)==2;
   String c=edge?"polished_andesite":(i==0&&v>=0||v==0&&i>=0)?"deepslate_tiles":"polished_diorite";
   dial(p,u,7+i,17+v,2,c);
  }
  for(int u=0;u<4;u++)dial(p,u,7,17,1,"chiseled_stone_bricks");
  p.at(8,24,8,"bell[attachment=ceiling,facing=north,powered=false]");
  p.fill(7,25,7,9,25,9,"stripped_spruce_log[axis=x]");
  // Four-way dark pyramidal hood with actual weather vane and timber eaves.
  for(int i=0;i<6;i++){
   int lo=2+i,hi=13-i,y=26+i;
   for(int x=lo;x<=hi;x++)for(int z=lo;z<=hi;z++){
    if(x!=lo&&x!=hi&&z!=lo&&z!=hi)continue;
    Facing high=x==lo?Facing.EAST:x==hi?Facing.WEST:z==lo?Facing.SOUTH:Facing.NORTH;
    p.at(x,y,z,i==5?"deepslate_tile_slab[type=top]":stairs("deepslate_tile",high));
   }
  }
  p.at(7,32,7,"stone_brick_wall");p.at(7,33,7,"lightning_rod[facing=up,powered=false,waterlogged=false]");
 }
 private static void dial(Lot p,int side,int a,int y,int b,String c){
  switch(side){case 0->p.at(a,y,b,c);case 1->p.at(15-b,y,a,c);case 2->p.at(15-a,y,15-b,c);default->p.at(b,y,15-a,c);}
 }
 private static void church(Lot p){
  p.fill(1,0,2,14,0,29,"stone_bricks");p.fill(7,0,0,9,0,29,"polished_andesite");
  p.fill(4,0,6,12,0,25,"polished_andesite");
  // Long nave and shallow polygon apse; not a single rectangular stone shell.
  p.fill(4,1,6,12,2,6,"stone_bricks");
  for(int z=6;z<=25;z++)for(int x:new int[]{3,13})for(int y=1;y<=10;y++){
   int q=(z-6)%5;
   String m=y<=2?"stone_bricks":q==0?"polished_andesite":q==2&&y>=4&&y<=8?
     ((y==4||y==8)?"yellow_stained_glass":(y%2==0?"red_stained_glass":"blue_stained_glass")):"calcite";
   p.at(x,y,z,m);
  }
  for(int x=3;x<=13;x++)for(int y=1;y<=10;y++){
   p.at(x,y,6,x==3||x==13||y<=2?"stone_bricks":"calcite");
   if(x<=5||x>=11||y>=8)p.at(x,y,25,y<=2?"stone_bricks":"calcite");
  }
  for(int y=1;y<=8;y++){
   for(int z=26;z<=27;z++){p.at(5,y,z,"calcite");p.at(11,y,z,"calcite");}
   p.at(6,y,28,"calcite");p.at(10,y,28,"calcite");
   for(int x=6;x<=10;x++)p.at(x,y,29,x==8&&y>=3&&y<=7?"purple_stained_glass":"calcite");
  }
  for(int x=4;x<=12;x++)for(int z=26;z<=29;z++)p.at(x,9,z,"deepslate_tile_slab[type=bottom]");
  for(int z=8;z<=24;z+=5)for(int x:new int[]{2,14}){
   p.fill(x,1,z,x,5,z,"stone_bricks");p.at(x,6,z,stairs("stone_brick",x==2?Facing.EAST:Facing.WEST));
  }
  for(int z=6;z<=26;z++)for(int x=2;x<=14;x++){
   int h=6-Math.abs(8-x);
   p.at(x,10+h,z,h==6?"dark_oak_slab[type=top]":stairs("dark_oak",x<8?Facing.EAST:Facing.WEST));
   if(z==6||z==25)for(int y=11;y<10+h;y++)
    p.at(x,y,z,"calcite");
  }
  for(int z:new int[]{9,14,19,24}){
   p.fill(4,9,z,12,9,z,"stripped_spruce_log[axis=x]");
   p.at(8,8,z,"lantern[hanging=true]");
  }
  for(int z:new int[]{10,13,16,19,22})for(int x:new int[]{5,6,10,11})
   p.at(x,1,z,stairs("spruce",Facing.NORTH));
  p.fill(6,1,26,10,1,27,"polished_andesite");
  p.pulpit(8,27);
  // Front narthex opens into the nave; bell turret sits over it, with a three-stone arch and colored rose.
  for(int z=3;z<=7;z++)for(int x=5;x<=11;x++)for(int y=1;y<=15;y++){
   if(x!=5&&x!=11&&z!=3&&z!=7)continue;
   if(y<=3&&x>=7&&x<=9&&(z==6||z==7))continue;
   p.at(x,y,z,y==4||y==11||x==5||x==11?"stone_bricks":
    y>=12&&x>=7&&x<=9?"iron_bars":"calcite");
  }
  // Remove the original front nave surface just inside the covered entrance. No block outside this plot touched.
  for(int x=7;x<=9;x++)for(int y=1;y<=3;y++)p.remove(x,y,6);
  p.door(8,3,"spruce");
  p.at(8,3,3,"chiseled_stone_bricks");
  for(int x:new int[]{7,9})p.at(x,4,3,"yellow_stained_glass");
  p.at(8,5,3,"blue_stained_glass");p.at(8,4,3,"red_stained_glass");p.at(8,6,3,"yellow_stained_glass");
  p.at(8,14,5,"bell[attachment=ceiling,facing=north,powered=false]");
  p.fill(7,15,4,9,15,6,"stripped_spruce_log[axis=x]");
  for(int r=0;r<4;r++)for(int x=4+r;x<=12-r;x++)for(int z=1+r;z<=9-r;z++){
   if(x==4+r||x==12-r||z==1+r||z==9-r)
    p.at(x,16+r,z,stairs("deepslate_tile",x==4+r?Facing.EAST:x==12-r?Facing.WEST:z==1+r?Facing.SOUTH:Facing.NORTH));
  }
  p.at(8,20,5,"deepslate_tile_wall");p.at(8,21,5,"lightning_rod[facing=up,powered=false,waterlogged=false]");
  p.at(5,1,2,"stone_brick_wall");p.at(5,2,2,"lantern[hanging=false]");
  p.at(11,1,2,"stone_brick_wall");p.at(11,2,2,"lantern[hanging=false]");
 }
 private static String stairs(String s,Facing f){
  return s+"_stairs[facing="+f.key()+",half=bottom,shape=straight,waterlogged=false]";
 }
 private static final class Lot {
  final int w,d; final Map<Pos,String> cells=new HashMap<>(); final List<Entrance> doors=new ArrayList<>();
  Lot(int a,int b){w=a;d=b;}
  void at(int x,int y,int z,String s){if(x<0||x>=w||z<0||z>=d||y<0)throw new IllegalArgumentException("outside landmark");cells.put(new Pos(x,y,z),"minecraft:"+s);}
  void remove(int x,int y,int z){cells.remove(new Pos(x,y,z));}
  void fill(int x0,int y0,int z0,int x1,int y1,int z1,String s){for(int x=x0;x<=x1;x++)for(int y=y0;y<=y1;y++)for(int z=z0;z<=z1;z++)at(x,y,z,s);}
  void door(int x,int z,String wood){
   String s=wood+"_door[facing=north,hinge=left,open=false,powered=false,half=";
   at(x,1,z,s+"lower]");at(x,2,z,s+"upper]");
   doors.add(new Entrance(new Pos(x,1,z),new Pos(x,1,0),Facing.NORTH));
  }
  void pulpit(int x,int z){at(x,2,z,"lectern[facing=north,has_book=false,powered=false]");}
  Pos rot(Pos p,Facing f){return switch(f){case NORTH->p;case EAST->new Pos(d-1-p.z(),p.y(),p.x());
   case SOUTH->new Pos(w-1-p.x(),p.y(),d-1-p.z());case WEST->new Pos(p.z(),p.y(),w-1-p.x());};}
  String rot(String s,Facing f){
   String v=DIR.matcher(s).replaceAll(m->Facing.valueOf(m.group().toUpperCase(Locale.ROOT)).rotate(f).key());
   if(f.ordinal()%2!=0){if(v.contains("axis=x"))v=v.replace("axis=x","axis=z");else if(v.contains("axis=z"))v=v.replace("axis=z","axis=x");}
   return v;
  }
  Blueprint finish(Facing f){
   var out=cells.entrySet().stream().map(e->new Cell(rot(e.getKey(),f),rot(e.getValue(),f)))
    .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
   return new Blueprint(f.ordinal()%2==0?w:d,f.ordinal()%2==0?d:w,
    out.stream().mapToInt(c->c.pos().y()).max().orElseThrow()+1,out,
    doors.stream().map(e->new Entrance(rot(e.lowerDoor(),f),rot(e.approach(),f),f)).toList());
  }
 }
}

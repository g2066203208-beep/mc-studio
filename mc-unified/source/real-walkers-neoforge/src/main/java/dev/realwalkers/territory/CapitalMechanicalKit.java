package dev.realwalkers.territory;
import java.util.*;
import java.util.regex.Pattern;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

public final class CapitalMechanicalKit {
 public enum Kind { FACTORY, WAREHOUSE, HOUSING }
 private static final Pattern DIR=Pattern.compile("(?<=facing=)(north|east|south|west)");
 private CapitalMechanicalKit(){}
 public static Blueprint build(Kind kind,Facing facing,long seed){
  var b=new Lot(); int variant=new SplittableRandom(seed ^ (kind.ordinal()+1)*0x9e3779b97f4a7c15L).nextInt(6);
  switch(kind){
   case FACTORY -> factory(b,variant);
   case WAREHOUSE -> warehouse(b,variant);
   case HOUSING -> housing(b,variant);
  }
  return b.finish(facing);
 }
 /** Four-parcel industrial hall. All visual steelwork is native iron/unpainted masonry;
  * production pad is reserved clear, with no pretend built machine or kinetic validation. */
 public static Blueprint largeFactory(Facing facing,long seed){
  var b=new Lot(32);int v=new SplittableRandom(seed).nextInt(4), eaves=10+(v%2), stack=eaves+9+v;
  String wall=(v%2==0?"bricks":"mud_bricks");
  b.box(2,0,2,29,0,29,"polished_andesite");
  b.box(8,0,7,23,0,24,"smooth_stone"); // 16×18 clear shopfloor for future real machinery
  for(int y=1;y<=eaves;y++)for(int x=2;x<=29;x++)for(int z=2;z<=29;z++){
   if(x!=2&&x!=29&&z!=2&&z!=29)continue;
   boolean post=(x==2||x==29)?z%5==2:x%5==2;
   b.p(x,y,z,y<=2?"stone_bricks":post?"polished_deepslate":y>=5&&y<=8?"gray_stained_glass_pane":wall);
  }
  for(int z:new int[]{6,12,18,24,28}){
   for(int x:new int[]{5,26}){
    b.box(x,0,z,x,1,z,"polished_deepslate");
    b.box(x,2,z,x,eaves,z,"iron_bars");
    b.p(x,2,z,"iron_block");
    b.p(x,eaves,z,"iron_block");
   }
   for(int x=5;x<=26;x++){
    b.p(x,eaves,z,"iron_bars");
    if(x%5==0)b.p(x,eaves,z,"iron_block");
   }
   for(int n=1;n<4;n++){
    b.p(5+n,eaves-n,z,"iron_bars");b.p(26-n,eaves-n,z,"iron_bars");
   }
  }
  for(int x=2;x<=29;x++){
   int rise=(x-2)%7/2, y=eaves+2+rise;
   b.box(x,y,1,x,y,30,(x-2)%7>=5?"gray_stained_glass":"deepslate_tile_slab[type=top]");
   b.box(x,eaves+1,2,x,y-1,2,wall);b.box(x,eaves+1,29,x,y-1,29,wall);
   if((x-2)%7==6&&x<29)b.box(x+1,eaves+3,2,x+1,y,29,"gray_stained_glass");
  }
  b.box(26,1,25,28,stack,27,wall);b.box(25,stack,24,29,stack,28,"polished_deepslate_slab[type=bottom]");
  b.entry(12,19,2,5,"polished_andesite");
  b.entry(3,5,2,3,"stone_bricks");
  for(int z:new int[]{5,11,17,23}){
   b.p(5,5,z,"wall_torch[facing=north]");
   b.p(26,5,z,"wall_torch[facing=north]");
  }
  return b.finish(facing);
 }
 private static void factory(Lot b,int v){
  int back=13+(v%2), wall=8+(v%3), stack=wall+7+(v%2);
  b.box(2,0,2,13,0,back,"polished_andesite");
  b.box(5,0,6,10,0,11,"smooth_stone"); // 6×6 machine pad, free interior overhead
  for(int y=1;y<=wall;y++){
   for(int x=2;x<=13;x++)for(int z=2;z<=back;z++){
    if(x!=2&&x!=13&&z!=2&&z!=back)continue;
    boolean frame=(x==2||x==13)?z%4==2:x%4==2;
    String id=y<=1?"stone_bricks":frame?"polished_andesite":y>=4&&y<=6&&(x==2||x==13||z==2)?"gray_stained_glass_pane":v%2==0?"bricks":"mud_bricks";
    b.p(x,y,z,id);
   }
  }
  for(int x=2;x<=13;x++){
   int rise=(x-2)%4, y=wall+1+rise;
   b.box(x,y,2,x,y,back,rise==3?"gray_stained_glass":"deepslate_tile_slab[type=top]");
   if(rise>0)b.box(x,wall+1,2,x,y-1,2,"bricks");
   if(rise>0)b.box(x,wall+1,back,x,y-1,back,"bricks");
   if(rise==3){
    if(x<13)b.box(x+1,wall+2,2,x+1,y,back,"gray_stained_glass");
    else b.box(x,wall+1,2,x,y-1,back,"gray_stained_glass");
   }
  }
  b.box(11,1,back-2,12,stack,back-1,"bricks");
  b.box(10,stack,back-3,13,stack,back,"polished_deepslate_slab[type=bottom]");
  b.p(11,stack+1,back-2,"polished_blackstone_wall");
  b.p(12,stack+1,back-2,"polished_blackstone_wall");
  b.entry(6,9,2,4,"polished_andesite");
  b.p(3,3,4,"wall_torch[facing=east]"); b.p(12,3,4,"wall_torch[facing=west]");
 }
 private static void warehouse(Lot b,int v){
  int depth=12+v%3, eaves=5+v%2;
  b.box(1,0,2,14,0,depth,"stone_bricks");
  for(int y=1;y<=eaves;y++)for(int x=1;x<=14;x++)for(int z=2;z<=depth;z++){
   if(x!=1&&x!=14&&z!=2&&z!=depth)continue;
   boolean frame=(x==1||x==14)?z%4==2:x%4==1;
   b.p(x,y,z,y==1?"cobbled_deepslate":frame?"stripped_spruce_log[axis=y]":
    y==eaves-1 && (z==depth ||x==1||x==14)?"orange_stained_glass_pane":y==eaves?"dark_oak_planks":"bricks");
  }
  for(int x=1;x<=14;x++){
   int rise=Math.min(x-1,14-x)/2, y=eaves+1+rise;
   for(int z=1;z<=depth+1;z++)b.p(x,y,z,(x==7||x==8)?"dark_oak_slab[type=top]":
    "dark_oak_stairs[facing="+(x<8?"east":"west")+",half=bottom,shape=straight]");
   if(rise>0){b.box(x,eaves+1,2,x,y-1,2,"spruce_planks");b.box(x,eaves+1,depth,x,y-1,depth,"spruce_planks");}
  }
  for(int z=6;z<depth;z++)if(z%2==0){
   b.p(3,1,z,"barrel[facing=up]");b.p(12,1,z,"barrel[facing=up]");
  }
  b.p(4,5,3,"stripped_spruce_log[axis=z]");b.p(11,5,3,"stripped_spruce_log[axis=z]");
  b.p(4,4,3,"lantern[hanging=true]");b.p(11,4,3,"lantern[hanging=true]");
  b.entry(5,10,2,4,"stone_bricks");
 }
 private static void housing(Lot b,int v){
  int stories=2+v%3, left=3+v%2, right=12-v%2, back=11+v%3, top=3*stories+1;
  String body=switch(v%3){case 0->"bricks";case 1->"light_gray_terracotta";default->"white_terracotta";};
  b.box(left,0,3,right,0,back,"spruce_planks");
  for(int y=1;y<=top;y++)for(int x=left;x<=right;x++)for(int z=3;z<=back;z++){
   if(x!=left&&x!=right&&z!=3&&z!=back)continue;
   boolean corner=(x==left||x==right)&&(z==3||z==back);
   boolean window=y%3==2&&((z==3||z==back)?x%3!=1:z%3!=1);
   b.p(x,y,z,y==1?"stone_bricks":corner?"stripped_spruce_log[axis=y]":window?"glass_pane":y%3==0?"spruce_planks":body);
  }
  for(int floor=1;floor<stories;floor++){
   b.box(left+1,floor*3,4,right-1,floor*3,back-1,"spruce_planks");
   for(int n=0;n<3;n++){
    int z=back-1-n, y=(floor-1)*3+1+n;
    b.p(left+1,y,z,"spruce_stairs[facing=north,half=bottom,shape=straight]");
    b.p(left+1,y+1,z,"air");b.p(left+1,y+2,z,"air");
   }
   b.p(right-1,floor*3+1,back-1,"bookshelf");
  }
  for(int x=left-1;x<=right+1;x++){
   int rise=Math.min(x-left+1,right+1-x), y=top+1+rise;
   b.box(x,y,2,x,y,back+1,rise>=4?"deepslate_tile_slab[type=top]":
       "deepslate_tile_stairs[facing="+(x<8?"east":"west")+",half=bottom,shape=straight]");
   if(rise>0&&x>=left&&x<=right){b.box(x,top+1,3,x,y-1,3,body);b.box(x,top+1,back,x,y-1,back,body);}
  }
  b.entry(7,8,3,2,"stone_bricks");
  b.p(7,1,3,"spruce_door[half=lower,facing=north,hinge=left,open=false,powered=false]");
  b.p(7,2,3,"spruce_door[half=upper,facing=north,hinge=left,open=false,powered=false]");
  b.p(8,1,3,"spruce_door[half=lower,facing=north,hinge=right,open=false,powered=false]");
  b.p(8,2,3,"spruce_door[half=upper,facing=north,hinge=right,open=false,powered=false]");
  b.p(right-1,1,back-1,"crafting_table");b.p(right-1,1,back-2,"furnace[facing=north]");
 }
 private static final class Lot {
  final int size; Lot(){this(16);} Lot(int size){this.size=size;}
  final Map<Pos,String> cells=new HashMap<>(); final List<Entrance> entries=new ArrayList<>();
  void p(int x,int y,int z,String state){
   if(x<0||z<0||x>=size||z>=size||y<0)throw new IllegalArgumentException("outside lot");
   cells.put(new Pos(x,y,z),"minecraft:"+state);
  }
  void box(int x,int y,int z,int x1,int y1,int z1,String state){
   for(int a=x;a<=x1;a++)for(int b=y;b<=y1;b++)for(int c=z;c<=z1;c++)p(a,b,c,state);
  }
  void entry(int minX,int maxX,int wallZ,int height,String paving){
   box(minX,0,0,maxX,0,wallZ,paving);
   box(minX,1,0,maxX,height,wallZ,"air");
   int mid=(minX+maxX)/2;entries.add(new Entrance(new Pos(mid,1,wallZ),new Pos(mid,1,0),Facing.NORTH));
  }
  Pos rot(Pos p,Facing f){return switch(f){
   case NORTH->p;case EAST->new Pos(size-1-p.z(),p.y(),p.x());case SOUTH->new Pos(size-1-p.x(),p.y(),size-1-p.z());case WEST->new Pos(p.z(),p.y(),size-1-p.x());
  };}
  Blueprint finish(Facing f){
   var list=cells.entrySet().stream().map(e->new Cell(rot(e.getKey(),f),
    DIR.matcher(e.getValue()).replaceAll(m->Facing.valueOf(m.group().toUpperCase(Locale.ROOT)).rotate(f).key())))
    .sorted(Comparator.comparingInt((Cell c)->c.pos().y()).thenComparingInt(c->c.pos().z()).thenComparingInt(c->c.pos().x())).toList();
   return new Blueprint(size,size,1+list.getLast().pos().y(),list,entries.stream().map(e->new Entrance(rot(e.lowerDoor(),f),rot(e.approach(),f),f)).toList());
  }
 }
}

package dev.realwalkers.territory;
import java.util.*;
/** Create 6.0.10 compact mill: nonzero water flow is required, not a decoration or perpetual source of stress. */
public final class MechanicalDriveBlueprint {
 public enum Facing { NORTH,EAST,SOUTH,WEST }
 public record Pos(int x,int y,int z){}
 public record Cell(Pos pos,String state){}
 /** y=0 feet. Place structure first and source last, then allow ordinary fluid/kinetic updates. */
 public record Kit(int width,int depth,List<Cell> structure,Cell lastWater,Pos flowProbe,Pos wheel,Pos shaft,Pos mill,Pos entrance){}
 private MechanicalDriveBlueprint(){}
 public static Kit build(Facing f){
   final int w=8,d=6;
   Map<Pos,String> c=new LinkedHashMap<>();
   for(int x=0;x<w;x++)for(int z=0;z<d;z++)c.put(new Pos(x,-1,z),"minecraft:stone_bricks");
   // Bounded one-source, five-cell stream at y=-2; water to the east drives the north side of the wheel.
   for(int x=0;x<=6;x++){
     c.put(new Pos(x,-3,1),"minecraft:stone_bricks");
     for(int z:new int[]{0,2})c.put(new Pos(x,-2,z),"minecraft:stone_bricks");
     c.put(new Pos(x,-2,1),x==0||x==6?"minecraft:stone_bricks":"minecraft:air");
   }
   Pos source=new Pos(1,-2,1),flow=new Pos(3,-2,1),wheel=new Pos(3,-2,2),shaft=new Pos(3,-1,2),
       mill=new Pos(3,0,2),entry=new Pos(3,0,5);
   c.remove(source); // the water block is placed distinctly after all channel and kinetic components
   c.put(wheel,"create:water_wheel[facing=up]");
   c.put(shaft,"create:shaft[axis=y]");
   c.put(mill,"create:millstone");
   for(int z=3;z<=5;z++)for(int y=0;y<=2;y++)c.put(new Pos(3,y,z),"minecraft:air");
   for(int x:new int[]{0,7})for(int z:new int[]{0,5})
       for(int y=0;y<=3;y++)c.put(new Pos(x,y,z),"minecraft:stripped_spruce_log[axis=y]");
   java.util.function.Function<Pos,Pos> r=p->switch(f){
      case NORTH->p;case EAST->new Pos(d-1-p.z,p.y,p.x);
      case SOUTH->new Pos(w-1-p.x,p.y,d-1-p.z);case WEST->new Pos(p.z,p.y,w-1-p.x);
   };
   return new Kit(f.ordinal()%2==0?w:d,f.ordinal()%2==0?d:w,
       c.entrySet().stream().map(e->new Cell(r.apply(e.getKey()),e.getValue())).toList(),
       new Cell(r.apply(source),"minecraft:water[level=0]"),r.apply(flow),r.apply(wheel),r.apply(shaft),r.apply(mill),r.apply(entry));
 }
}

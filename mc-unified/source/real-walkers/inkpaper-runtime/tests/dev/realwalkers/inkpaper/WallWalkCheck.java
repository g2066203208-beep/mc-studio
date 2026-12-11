package dev.realwalkers.inkpaper;
import java.util.HashSet;
import static dev.realwalkers.inkpaper.WallWalk.*;
public final class WallWalkCheck{
 static final class Grid implements World{
  final HashSet<Cell> solid=new HashSet<>(),unloaded=new HashSet<>();
  public boolean loaded(Cell p){return !unloaded.contains(p);}
  public boolean supports(Cell p,Face direction){return solid.contains(p);}
  public boolean air(Cell p){return !solid.contains(p);}
  void addWall(Cell p){solid.add(p);solid.add(p.up());}
 }
 static void require(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] argv){
  for(var facing:Face.values())for(int side:new int[]{-1,1}){
   var g=new Grid(); var block=new Cell(0,2,0);var a=new Anchor(block,facing);
   require(advance(g,a,side).change()==Change.DETACHED);
   g.addWall(block);
   var b=advance(g,a,side);require(b.change()==Change.OUTER_CORNER);
   var next=block.add(facing.tangent(side));
   var diagonal=next.add(facing);
   double radius=.021;
   for(int i=0;i<=100;i++){
    var q=outerPose(a,b.anchor(),i/100.,radius);
    double u=q.nx(),v=q.nz();
    require(Math.abs(u*u+v*v-1)<1e-8);
    require(q.x()<0||q.x()>1||q.z()<0||q.z()>1);
    if(i==0)require(q.nx()==facing.x&&q.nz()==facing.z);
   }
   g.unloaded.add(diagonal.up());require(advance(g,a,side).change()==Change.BLOCKED);g.unloaded.clear();
   g.solid.add(diagonal.up());require(advance(g,a,side).change()==Change.BLOCKED);g.solid.remove(diagonal.up());
   g.addWall(next);
   var along=advance(g,a,side);require(along.change()==Change.STRAIGHT&&along.anchor().wall().equals(next));
  }
  var g=new Grid(); var start=new Cell(8,10,5); var a=new Anchor(start,Face.NORTH);
  g.addWall(new Cell(8,9,5));g.addWall(start);g.addWall(start.up());
  require(vertical(g,a,1).anchor().wall().y()==11);
  require(vertical(g,a,-1).anchor().wall().y()==9);
  g.unloaded.add(start.up().up());require(vertical(g,a,1).change()==Change.BLOCKED);
  System.out.println("WallWalkCheck: eight left/right directions and up/down; supported straight travel, outward arc, blocked, unloaded, detached OK");
 }
}

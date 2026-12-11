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
  for(var facing:Face.values())if(facing.y==0)for(int side:new int[]{-1,1}){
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
  for(var facing:Face.values())if(facing.y==0)for(int dir:new int[]{-1,1}){
   var scene=new Grid();var base=new Cell(0,4,0);var wall=new Anchor(base,facing);
   scene.addWall(base);
   var end=dir==1?base.up():base;var inside=end.add(facing.opposite());
   require(fold(scene,wall,dir)==null);
   scene.solid.add(inside);
   var f=fold(scene,wall,dir);require(f!=null&&supportsFold(scene,f));
   for(int sign:new int[]{-1,1}){
    var side=facing.tangent(sign);
    require(horizontalSide(scene,f,sign)==side);
    scene.solid.add(inside.add(side).add(f.floor()));
    require(horizontalSide(scene,f,sign)==null);
    scene.solid.remove(inside.add(side).add(f.floor()));
   }
   var edge=end.add(f.floor());var dest=inside.add(f.floor());
   for(var block:new Cell[]{edge,dest,edge.add(facing)}){
    scene.solid.add(block);require(fold(scene,wall,dir)==null);scene.solid.remove(block);
    scene.unloaded.add(block);require(fold(scene,wall,dir)==null);scene.unloaded.remove(block);
   }
   for(int i=0;i<=1000;i++){
    var q=foldPose(f,i/1000.,.013);
    require(Math.abs(q.nx()*q.ux()+q.ny()*q.uy()+q.nz()*q.uz())<1e-8);
    for(double d=-1;d<=1.001;d+=.05){
     double x=q.x()+d*q.ux(), y=q.y()+d*q.uy(), z=q.z()+d*q.uz();
     require(!scene.solid.contains(new Cell((int)Math.floor(x),(int)Math.floor(y),(int)Math.floor(z))));
    }
   }
   var b=foldPose(f,1,.013);require(b.ny()==dir&&(dir>0?b.y()>6:b.y()<4));
  }
  System.out.println("WallWalkCheck: eight left/right directions and eight floor/ceiling folds; supported straight travel, outward arc, blocked, unloaded, detached OK");
 }
}

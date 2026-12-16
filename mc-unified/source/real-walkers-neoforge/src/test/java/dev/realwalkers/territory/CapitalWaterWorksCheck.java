package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.CapitalWaterWorks.*;
final class CapitalWaterWorksCheck {
 static boolean water(String s){return s!=null&&s.startsWith("minecraft:water");}
 static boolean solid(String s){return s!=null&&!water(s)&&!s.equals("minecraft:air");}
 public static void main(String[] args){
  int n=0;
  for(Facing f:Facing.values())for(int deep=1;deep<=4;deep++)for(int wide=5;wide<=15;wide+=2){
   for(var b:List.of(canal(wide,24,deep,f),river(wide,40,deep,4,f),pond(wide,17,deep,f),riverBridge(wide,40,deep,4,7,f),square(17,23,7,f))){
    for(var e:b.blocks().entrySet()){
      var p=e.getKey();assert p.x()>=0&&p.x()<b.width()&&p.z()>=0&&p.z()<b.depth();
      if(!water(e.getValue()))continue;
      var down=b.blocks().get(new Pos(p.x(),p.y()-1,p.z()));assert solid(down)||water(down);
      for(var ds:new int[][]{{-1,0},{1,0},{0,-1},{0,1}}){
       var side=b.blocks().get(new Pos(p.x()+ds[0],p.y(),p.z()+ds[1]));assert solid(side)||water(side):p;
      }
    }
    for(var port:b.ports()){
      var p=port.feet();int dx=port.outward()==Facing.EAST||port.outward()==Facing.WEST?1:0;
      int dz=1-dx;
      for(int i=0;i<(dx==1?b.width():b.depth());i++)for(int k=-port.clearWidth()/2;k<=port.clearWidth()/2;k++){
        int x=dx==1?i:p.x()+k,z=dx==1?p.z()+k:i;
        assert solid(b.blocks().get(new Pos(x,-1,z)));
        for(int y=0;y<=3;y++)assert "minecraft:air".equals(b.blocks().get(new Pos(x,y,z)));
      }
    }
    n++;
   }
  }
  try{river(7,8,2,7,Facing.NORTH);throw new AssertionError("unsafe drift accepted");}catch(IllegalArgumentException ok){}
  try{riverBridge(7,20,2,2,6,Facing.NORTH);throw new AssertionError("even width accepted");}catch(IllegalArgumentException ok){}
  System.out.println("CapitalWaterWorksCheck PASS blueprints="+n);
 }
}

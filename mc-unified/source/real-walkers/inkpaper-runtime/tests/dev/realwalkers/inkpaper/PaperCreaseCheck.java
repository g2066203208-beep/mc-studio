package dev.realwalkers.inkpaper;
import static dev.realwalkers.inkpaper.WallWalk.*;
public final class PaperCreaseCheck {
 static void eq(double a,double b){if(Math.abs(a-b)>1e-8)throw new AssertionError(a+" != "+b);}
 static void check(PaperCrease.Map m){
  double split=m.split();
  var a=m.point(m.vertical()?0:split,m.vertical()?split:1,true,0);
  var b=m.point(m.vertical()?0:split,m.vertical()?split:1,false,0);
  eq(a.x(),b.x());eq(a.y(),b.y());eq(a.z(),b.z());
  for(int i=0;i<=16;i++)for(int j=0;j<=32;j++){
   double x=i/16.-.5,y=j/16.;
   boolean first=m.before(x,y);
   var n=first?m.oldNormal():m.newNormal();
   eq(m.point(x,y,first,0).dot(n),m.seam().dot(n));
  }
 }
 public static void main(String... args){
  var c=new Cell(1,2,3);
  for(var f:Face.values())if(f.y==0)for(int side:new int[]{-1,1})for(int i=0;i<=100;i++){
   check(PaperCrease.vertical(new Fold(c,f,side>0?Face.UP:Face.DOWN),i/100.,.013));
   check(PaperCrease.lateral(new Anchor(c,f),new Anchor(c,f.tangent(side)),2,i/100.,.013));
  }
  System.out.println("PaperCreaseCheck: both sheet pieces meet at crease and stay on the two support planes at all sampled steps");
 }
}

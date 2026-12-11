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
   for(var vertical:new Face[]{Face.UP,Face.DOWN}){
    var fold=new Fold(c,f,vertical);
    check(PaperCrease.vertical(fold,i/100.,.013));
    var sideways=PaperCrease.horizontalSide(fold,f.tangent(side),i/100.,.013);
    check(sideways);
    eq(sideways.crossAxis().y(),0);
    for(double x:new double[]{-.5,0,.5})if(i==0) {
     var p=PaperCrease.vertical(fold,1,.013).point(x,1,false,0);
     var q=sideways.point(x,1,true,0);
     eq(p.x(),q.x());eq(p.y(),q.y());eq(p.z(),q.z());
    }
   }
   check(PaperCrease.lateral(new Anchor(c,f),new Anchor(c,f.tangent(side)),2,i/100.,.013));
  }
  System.out.println("PaperCreaseCheck: both sheet pieces meet at crease and stay on the two support planes at all sampled steps");
 }
}

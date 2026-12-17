package dev.realwalkers;

import java.util.*;

/** Arc-length resampled mathematical curves, independent of Minecraft or the attached effect. */
public final class ArcaneCurves {
 public static final int SAMPLES=96;
 public enum Shape{
  LOG_SPIRAL("对数螺线"),ROSE("玫瑰线"),LISSAJOUS("利萨如曲线"),LEMNISCATE("伯努利双纽线"),
  HYPOCYCLOID("内摆线"),SUPERELLIPSE("超椭圆"),TORUS_KNOT("环面结"),LORENZ("洛伦兹吸引子");
  public final String display;Shape(String s){this.display=s;}
 }
 public enum Effect{
  IMPULSE("冲击"),PUSH("推退"),SNARE("迟缓"),REVEAL("显形"),MEND("愈合"),WARD("护盾");
  public final String display;Effect(String s){this.display=s;}
 }
 public enum Tempo{
  FLOW("循线"),COUNTER("折返"),PULSE("分段脉冲");
  public final String display;Tempo(String s){this.display=s;}
 }
 public enum Plane{
  GROUND("贴地平面"),GATE("垂直法阵"),SIGHT("视线平面");
  public final String display;Plane(String s){this.display=s;}
 }
 public enum Scale{
  SMALL("近域",2.6,1),MEDIUM("中域",4.3,2),LARGE("广域",6.1,3);
  public final String display;public final double radius;public final int cost;
  Scale(String s,double r,int n){display=s;radius=r;cost=n;}
 }
 public record Spell(Shape shape,Effect effect,Tempo tempo,Plane plane,Scale scale){}
 public record V(double x,double y,double z){
  V add(V o){return new V(x+o.x,y+o.y,z+o.z);}
  V sub(V o){return new V(x-o.x,y-o.y,z-o.z);}
  V mul(double k){return new V(x*k,y*k,z*k);}
  double length(){return Math.sqrt(x*x+y*y+z*z);}
 }
 private static final Map<Shape,List<V>> PATHS=new EnumMap<>(Shape.class);
 private static final double TAU=2*Math.PI;
 static {for(var shape:Shape.values())PATHS.put(shape,sample(shape));}
 private ArcaneCurves(){}
 public static List<V> path(Shape shape){return PATHS.get(shape);}
 public static int combinations(){return Shape.values().length*Effect.values().length*Tempo.values().length*Plane.values().length*Scale.values().length;}
 public static int progress(Tempo tempo,int frame){
  int n=SAMPLES-1;
  return switch(tempo){
   case FLOW,PULSE->Math.clamp(frame,0,n);
   case COUNTER->frame<=n?Math.max(frame,0):Math.max(0,2*n-frame);
  };
 }
 public static int frameCount(Tempo tempo){return tempo==Tempo.COUNTER?2*SAMPLES-1:SAMPLES;}
 public static boolean pulseWindow(Tempo tempo,int elapsed){return tempo!=Tempo.PULSE||elapsed%18<9;}
 private static List<V> sample(Shape shape){
  var raw=new ArrayList<V>();int count=360;
  if(shape==Shape.LORENZ){
   V state=new V(.13,1.09,19.8);
   for(int n=0;n<1400;n++){state=rk4(state,.014);if(n>=680&&n%2==0)raw.add(state);}
  }else for(int n=0;n<=count;n++){
   double a=TAU*n/count,c=Math.cos(a),s=Math.sin(a);
   raw.add(switch(shape){
    case LOG_SPIRAL->{double r=Math.exp(.36*(a-TAU));yield new V(r*Math.cos(1.45*a),r*Math.sin(1.45*a),.21*(a/TAU-.5));}
    case ROSE->{double r=Math.cos(5*a);yield new V(r*c,r*s,0);}
    case LISSAJOUS-> new V(Math.sin(3*a+Math.PI/4),.87*Math.sin(4*a),.15*Math.cos(2*a));
    case LEMNISCATE->{double d=1+s*s;yield new V(c/d,s*c/d,0);}
    case HYPOCYCLOID->new V((3*c+Math.cos(3*a))/4,(3*s-Math.sin(3*a))/4,.08*Math.sin(4*a));
    case SUPERELLIPSE->new V(Math.copySign(Math.pow(Math.abs(c),.48),c),Math.copySign(Math.pow(Math.abs(s),.48),s),.11*Math.sin(4*a));
    case TORUS_KNOT->{double radius=.71+.25*Math.cos(3*a);yield new V(radius*Math.cos(2*a),radius*Math.sin(2*a),.35*Math.sin(3*a));}
    default->throw new IllegalStateException();
   });
  }
  V center=shape==Shape.LORENZ?new V(0,0,24):new V(0,0,0);
  double max=raw.stream().map(v->v.sub(center)).mapToDouble(V::length).max().orElseThrow();
  return arcLength(raw.stream().map(v->v.sub(center).mul(1/max)).toList());
 }
 private static List<V> arcLength(List<V> raw){
  var cumulative=new double[raw.size()];
  for(int i=1;i<raw.size();i++)cumulative[i]=cumulative[i-1]+raw.get(i).sub(raw.get(i-1)).length();
  var out=new ArrayList<V>();int j=1;
  for(int i=0;i<SAMPLES;i++){
   double at=cumulative[cumulative.length-1]*i/(SAMPLES-1);
   while(j<cumulative.length-1&&cumulative[j]<at)j++;
   double q=(at-cumulative[j-1])/Math.max(1e-12,cumulative[j]-cumulative[j-1]);
   V left=raw.get(j-1);out.add(left.add(raw.get(j).sub(left).mul(q)));
  }
  return List.copyOf(out);
 }
 private static V lorenz(V a){return new V(10*(a.y-a.x),a.x*(28-a.z)-a.y,a.x*a.y-(8d/3)*a.z);}
 private static V rk4(V p,double dt){
  V a=lorenz(p),b=lorenz(p.add(a.mul(dt*.5))),c=lorenz(p.add(b.mul(dt*.5))),d=lorenz(p.add(c.mul(dt)));
  return p.add(a.add(b.mul(2)).add(c.mul(2)).add(d).mul(dt/6));
 }
}

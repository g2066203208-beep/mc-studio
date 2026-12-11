package dev.realwalkers;
import java.util.*;

final class WoundLayout {
 static final double MIN_GAP=2.4;
 enum Face { RIGHT, FRONT, LEFT, BACK }
 record Part(int u,int v,int ou,int ov,int w,int h,Face face){}
 record Cut(Part p,int x,int y,int w,int h,int[][] pixels){}
 record Point(double x,double y,double z) {
  double gap2(Point b){double a=x-b.x,c=y-b.y,d=z-b.z;return a*a+c*c+d*d;}
 }
 private record Box(int u,int v,int ou,int ov,int width,int depth,int height,double x,double y,double z) {
  Part side(Face f){
   int a=switch(f){case RIGHT->0;case FRONT->depth;case LEFT->depth+width;case BACK->2*depth+width;};
   return new Part(u+a,v+depth,ou+a,ov+depth,f==Face.LEFT||f==Face.RIGHT?depth:width,height,f);
  }
  Point coord(Face f,int ix,int iy){
   double i=ix+.5,j=iy+.5;
   return switch(f){
    case FRONT->new Point(x+i-width*.5,y-depth*.5,z+height*.5-j);
    case BACK ->new Point(x+width*.5-i,y+depth*.5,z+height*.5-j);
    case RIGHT->new Point(x-width*.5,y+depth*.5-i,z+height*.5-j);
    case LEFT ->new Point(x+width*.5,y-depth*.5+i,z+height*.5-j);
   };
  }
 }
 private record Slot(Box b,Face[] allowed,int mw,int xw,int mh,int xh,int type){}
 private static Face[] faces(Face...f){return f;}
 private static final int[][] DIR={{1,0},{0,1},{-1,0},{0,-1}};
 static List<Cut> make(UUID id,boolean slim) {
  var r=new SplittableRandom(id.getMostSignificantBits()^Long.rotateLeft(id.getLeastSignificantBits(),33)^0x65c23e5449984301L);
  var head=new Box(0,0,32,0,8,8,8,0,0,28);
  var torso=new Box(16,16,16,32,8,4,12,0,0,18);
  int arm=slim?3:4;double off=4+arm*.5;
  var ra=new Box(40,16,40,32,arm,4,12,-off,0,18);
  var la=new Box(32,48,48,48,arm,4,12,off,0,18);
  var rl=new Box(0,16,0,32,4,4,12,-2,0,6);
  var ll=new Box(16,48,0,48,4,4,12,2,0,6);
  for(int retry=0;retry<35;retry++){
   boolean mirror=r.nextBoolean(),fr=r.nextBoolean();
   var f=fr?Face.FRONT:Face.BACK;var other=fr?Face.BACK:Face.FRONT;
   var slots=List.of(new Slot(torso,faces(f),5,6,6,8,1),new Slot(head,Face.values(),4,5,4,6,0),
        new Slot(ra,fr?faces(Face.RIGHT,Face.BACK):faces(Face.RIGHT),3,4,4,6,2),
        new Slot(la,faces(Face.LEFT),3,4,4,6,3),
        new Slot(mirror?rl:ll,faces(other),3,4,4,6,4),
        new Slot(mirror?ll:rl,faces(Face.LEFT,Face.RIGHT),3,4,4,6,5));
   var all=new ArrayList<Cut>();var occupied=new ArrayList<Point>();var views=EnumSet.noneOf(Face.class);int fronts=0;
   for(var slot:slots){
    boolean placed=false;
    tryPlace: for(int attempt=0;attempt<220;attempt++){
     var face=slot.allowed[r.nextInt(slot.allowed.length)];if(face==Face.FRONT&&fronts==2)continue;
     var p=slot.b.side(face);int w=r.nextInt(slot.mw,Math.min(slot.xw,p.w)+1),h=r.nextInt(slot.mh,Math.min(slot.xh,p.h)+1);
     int x=r.nextInt(p.w-w+1),y=r.nextInt(1,Math.max(1,p.h-h-1)+1);
     if(slot.type==0&&face==Face.FRONT)x=mirror?0:p.w-w;
     if(slot.type==2||slot.type==3)y=(slot.type==2)==mirror?r.nextInt(1,5):r.nextInt(4,p.h-h+1);
     var glyph=shape(w,h,r,slot.type==1);if(glyph==null)continue;
     var added=new ArrayList<Point>();
     for(int j=0;j<h;j++)for(int i=0;i<w;i++)if(glyph[j][i]>0){
      var q=slot.b.coord(face,i+x,j+y);
      for(var z:occupied)if(q.gap2(z)<MIN_GAP*MIN_GAP)continue tryPlace;
      added.add(q);
     }
     occupied.addAll(added);views.add(face);if(face==Face.FRONT)fronts++;
     all.add(new Cut(p,x,y,w,h,glyph));placed=true;break;
    }
    if(!placed)break;
   }
   if(all.size()==6&&views.size()==4)return List.copyOf(all);
  }
  throw new IllegalStateException("Could not place non-overlapping wound layout");
 }
 private static int[][] shape(int w,int h,SplittableRandom r,boolean ribs) {
  var a=new int[h][w];double lean=(r.nextBoolean()?1:-1)*r.nextDouble(.11,.26), bias=r.nextDouble(-.32,.32);
  int sx=-1,sy=-1;
  for(int y=0;y<h;y++){
   double t=y/(double)(h-1);
   double ctr=(w-1)*.5+bias+(t-.5)*lean*(w-1)+r.nextDouble(-.40,.40);
   double span=(w-1)*(.44+.47*(1-Math.abs(2*t-1)))*.5;
   for(int x=0;x<w;x++)if(Math.abs(x-ctr)<=span+.43+r.nextDouble(-.26,.26)){
    a[y][x]=1;if(sx<0){sx=x;sy=y;}
   }
  }
  if(sx<0)return null;
  var c=new int[h][w];c[sy][sx]=1;var connected=new ArrayList<int[]>();connected.add(new int[]{sx,sy});
  for(int k=0;k<connected.size();k++){
   int[] p=connected.get(k);
   for(int[] d:DIR){
    int x=p[0]+d[0],y=p[1]+d[1];
    if(inside(w,h,x,y)&&a[y][x]>0&&c[y][x]==0){c[y][x]=1;connected.add(new int[]{x,y});}
   }
  }
  if(connected.size()<Math.max(10,(int)(w*h*.43))||connected.size()>=w*h-1)return null;
  int col=-1;
  for(int k=0;k<w;k++){
   int x=(w/2+k)%w,n=0;
   for(int y=1;y<h-1;y++)if(c[y][x]!=0&&neighbours(c,w,h,x,y)>=3)n++;
   if(n>=3){col=x;break;}
  }
  if(col<0)return null;
  var out=new int[h][w];
  for(var q:connected){
   int x=q[0],y=q[1],n=neighbours(c,w,h,x,y);
   boolean bone=y>0&&y<h-1&&n>=3&&(x==col||(ribs&&y%2==0&&Math.abs(x-col)<=1));
   out[y][x]=bone?((x+y)%4==0?4:5):n<4?(r.nextInt(5)<3?2:1):3;
  }
  return out;
 }
 private static boolean inside(int w,int h,int x,int y){return x>=0&&x<w&&y>=0&&y<h;}
 private static int neighbours(int[][] c,int w,int h,int x,int y){int s=0;for(int[] d:DIR){int u=x+d[0],v=y+d[1];if(inside(w,h,u,v)&&c[v][u]>0)s++;}return s;}
}

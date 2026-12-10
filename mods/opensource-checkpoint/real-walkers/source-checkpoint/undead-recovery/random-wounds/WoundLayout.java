package dev.realwalkers;

import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;

final class WoundLayout {
 enum Face { RIGHT, FRONT, LEFT, BACK }
 record Part(int u,int v,int ou,int ov,int w,int h,Face face){}
 record Cut(Part p,int x,int y,int w,int h,int[][] pixels){}
 private record Box(int u,int v,int ou,int ov,int width,int depth,int height) {
  Part side(Face f) {
   int offset=switch(f){case RIGHT->0;case FRONT->depth;case LEFT->depth+width;case BACK->2*depth+width;};
   int span=f==Face.LEFT||f==Face.RIGHT?depth:width;
   return new Part(u+offset,v+depth,ou+offset,ov+depth,span,height,f);
  }
 }

 static List<Cut> make(UUID id,boolean slim) {
  var r=new SplittableRandom(id.getMostSignificantBits()^Long.rotateLeft(id.getLeastSignificantBits(),33)^0x27f7d01b5bca7d71L);
  var head=new Box(0,0,32,0,8,8,8);
  var torso=new Box(16,16,16,32,8,4,12);
  var ra=new Box(40,16,40,32,slim?3:4,4,12);
  var la=new Box(32,48,48,48,slim?3:4,4,12);
  var rl=new Box(0,16,0,32,4,4,12);
  var ll=new Box(16,48,0,48,4,4,12);
  boolean mirror=r.nextBoolean();
  Face outside=mirror?Face.LEFT:Face.RIGHT, across=mirror?Face.RIGHT:Face.LEFT;

  // One readable mark from the front, the main tear on the ribs, with smaller
  // marks broken up around the two sides and behind. Opposite limbs sit at different heights.
  Part h=head.side(Face.FRONT);
  Part t=torso.side(outside);
  Part a=(mirror?la:ra).side(outside);
  Part b=(mirror?ra:la).side(r.nextBoolean()?across:Face.BACK);
  boolean backLeg=r.nextBoolean();
  Part l1=(mirror?rl:ll).side(backLeg?Face.BACK:across);
  Part l2=(mirror?ll:rl).side(backLeg?across:Face.BACK);
  return List.of(
   cut(h, mirror?1:5,r.nextInt(1,4),3,4,r),
   cut(t,r.nextInt(2),r.nextInt(3,6),3,6,r),
   cut(a,r.nextInt(2),r.nextInt(1,4),3,4,r),
   cut(b,r.nextInt(2),r.nextInt(6,8),2,4,r),
   cut(l1,r.nextInt(2),r.nextInt(2,5),3,5,r),
   cut(l2,r.nextInt(2),r.nextInt(7,9),2,3,r));
 }

 private static Cut cut(Part p,int x,int y,int w,int h,SplittableRandom r){
  x=Math.clamp(x,0,p.w-w); y=Math.clamp(y,0,p.h-h);
  int[][] a=new int[h][w];
  int lean=r.nextBoolean()?1:-1;
  // Rows build a connected, tapered tear with one change of direction.
  // No rectangle outlines, evenly spaced speckles, or full-width forearm bands.
  for(int j=0;j<h;j++){
   boolean tip=j==0||j==h-1;
   int shift=j<=h/2?lean:-lean;
   int c=w==2?(shift>0?1:0):(tip?(shift>0?2:0):1);
   if(tip && w==3)c=shift>0?2:0;
   if(j==1||j==h-2)c=w/2;
   a[j][c]=tip?1:3;
   if(!tip){
    int next=Math.clamp(c+(j%2==0?lean:-lean),0,w-1);
    if(next==c)next=(c+1)%w;
    a[j][next]=r.nextBoolean()?1:2;
    // Neighbouring rows meet at an edge; avoid disconnected corner pixels.
    if(j==1||j==h-2){
     int end=j==1?(w==3?(lean>0?2:0):(lean>0?1:0)):(w==3?(lean<0?2:0):(lean<0?1:0));
     a[j][end]=2;
    }
   }
  }
  final int b=Math.min(h-2,1+r.nextInt(2));
  a[b][w/2]=5;
  if(b+1<h-1)a[b+1][w/2]=4;
  else if(b-1>0)a[b-1][w/2]=4;
  return new Cut(p,x,y,w,h,a);
 }
}

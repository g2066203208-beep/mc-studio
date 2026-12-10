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
  Part t=torso.side(Face.BACK);
  Part a=(mirror?la:ra).side(outside);
  Part b=(mirror?ra:la).side(across);
  Part l1=(mirror?rl:ll).side(r.nextBoolean()?Face.BACK:across);
  Part l2=(mirror?ll:rl).side(outside);
  return List.of(
   cut(h, mirror?1:4,r.nextInt(1,3),SHAPES[0],r),
   cut(t,mirror?r.nextInt(2,4):r.nextInt(0,2),r.nextInt(2,5),SHAPES[1],r),
   cut(a,r.nextInt(2),r.nextInt(1,4),SHAPES[2],r),
   cut(b,r.nextInt(2),r.nextInt(6,8),SHAPES[3],r),
   cut(l1,r.nextInt(2),r.nextInt(2,5),SHAPES[3],r),
   cut(l2,r.nextInt(2),r.nextInt(7,9),SHAPES[2],r));
 }

 // 1/2: recessed red-brown flesh along the irregular margin; 3: cavity;
 // 4/5: a continuous shadow/highlight group for visible ivory, not tiny dots.
 private static final String[][][] SHAPES={
  {{".21.","254.","2541",".452",".12."},{".12.","1452","254.",".454","..1."}},
  {{".21..","2541.","2452.",".4551",".2452","..21."},{"..12.",".1452","2541.","2451.",".4542","..21."}},
  {{".21","254",".45","142",".1."},{"..2",".25","145","254",".1."}},
  {{"12.","254",".54",".42","..1"},{".1.","154","254",".45","..2"}}
 };
 private static Cut cut(Part p,int x,int y,String[][] variants,SplittableRandom r){
  String[] rows=variants[r.nextInt(variants.length)];
  int h=rows.length,w=rows[0].length();
  x=Math.clamp(x,0,p.w-w);y=Math.clamp(y,0,p.h-h);
  boolean flip=r.nextBoolean();
  int[][] a=new int[h][w];
  for(int j=0;j<h;j++)for(int i=0;i<w;i++){
   char c=rows[j].charAt(flip?w-i-1:i);a[j][i]=c=='.'?0:c-'0';
  }
  return new Cut(p,x,y,w,h,a);
 }
}

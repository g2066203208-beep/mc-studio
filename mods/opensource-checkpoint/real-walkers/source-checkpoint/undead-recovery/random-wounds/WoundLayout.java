package dev.realwalkers;
import java.util.*;
final class WoundLayout {
 record Part(int u,int v,int ou,int ov,int w,int h){}
 record Cut(Part p,int x,int y,int w,int h,int[][] pixels){}
 static List<Cut> make(UUID id,boolean slim) {
  var rng=new SplittableRandom(id.getMostSignificantBits()^Long.rotateLeft(id.getLeastSignificantBits(),33)^0x27f7d01b5bca7d71L);
  int arm=slim?3:4;
  var head=new Part(8,8,40,8,8,8);var chest=new Part(20,20,20,36,8,12);
  var ra=new Part(44,20,44,36,arm,12);var la=new Part(36,52,52,52,arm,12);
  var rl=new Part(4,20,4,36,4,12);var ll=new Part(20,52,4,52,4,12);
  int side=rng.nextInt(2), headW=rng.nextInt(3,5);
  int rightLeg=rng.nextBoolean()?rng.nextInt(1,4):rng.nextInt(6,8);
  int leftLeg=rightLeg<=3?rng.nextInt(6,8):rng.nextInt(1,4);
  int rightArm=rng.nextBoolean()?rng.nextInt(2,4):rng.nextInt(5,7);
  int leftArm=rightArm<=3?rng.nextInt(5,7):rng.nextInt(2,4);
  return List.of(
   cut(head,side==0?0:8-headW,rng.nextInt(0,3),headW,rng.nextInt(4,6),rng),
   cut(chest,side==0?rng.nextInt(2,4):rng.nextInt(0,2),rng.nextInt(1,5),rng.nextInt(4,6),rng.nextInt(6,8),rng),
   cut(ra,0,rightArm,arm,rng.nextInt(5,7),rng),
   cut(la,0,leftArm,arm,rng.nextInt(5,7),rng),
   cut(rl,rng.nextInt(0,2),rightLeg,3,rightLeg<=3?rng.nextInt(5,7):rng.nextInt(4,6),rng),
   cut(ll,rng.nextInt(0,2),leftLeg,3,leftLeg<=3?rng.nextInt(5,7):rng.nextInt(4,6),rng));
 }
 private static Cut cut(Part p,int x,int y,int w,int h,SplittableRandom r){
  x=Math.clamp(x,0,p.w-w);y=Math.clamp(y,0,p.h-h);
  final int[][] a=new int[h][w];
  double bend=r.nextDouble(-.30,.30);
  for(int j=0;j<h;j++)for(int i=0;i<w;i++){
   double xx=(2.0*i/(w-1)-1)-bend*(j/(double)(h-1)-.5); double zz=2.0*j/(h-1)-1;
   double d=xx*xx*.63+zz*zz*.67+r.nextDouble(-.16,.15);
   if(d>1.20)continue;
   a[j][i]=d>.64?(r.nextBoolean()?1:2):3;
  }
  int boneX=w/2, boneY=1+r.nextInt(Math.max(1,h-3));
  a[boneY][boneX]=5;a[Math.min(h-2,boneY+1)][boneX]=4;
  if(w>=4)a[boneY][boneX-1]=4;
  if(h>=6) a[Math.max(1,boneY-2)][boneX]=4;
  return new Cut(p,x,y,w,h,a);
 }
}

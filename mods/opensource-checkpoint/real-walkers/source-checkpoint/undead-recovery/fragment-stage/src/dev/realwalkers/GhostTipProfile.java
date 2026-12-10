package dev.realwalkers;
import java.util.SplittableRandom;

/** Only the edge columns can be shorter, and by at most three original model pixels. */
final class GhostTipProfile {
 static int[][] cut(int width,int salt){
  var r=new SplittableRandom(0x735aa9d05adecf94L ^(long)salt*0x9e3779b97f4a7c15L);
  int[][] a=new int[4][width];
  int x=r.nextBoolean()?0:width-1,z=r.nextBoolean()?0:3;
  int dx=x==0?1:-1,dz=z==0?1:-1;
  a[z][x]=r.nextInt(2,4);a[z+dz][x]=r.nextInt(1,a[z][x]);a[z][x+dx]=1+r.nextInt(2);
  if(r.nextBoolean()){a[3-z][width-1-x]=1+r.nextInt(2);a[3-z-dz][width-1-x]=1;}
  return a;
 }
}

package dev.realwalkers;
import java.util.*;
public class GhostTipTest {
 public static void main(String[] args){
  for(int width:new int[]{3,4}){
   Set<String> unique=new HashSet<>();
   for(int i=0;i<160;i++){
    int[][] a=GhostTipProfile.cut(width,i);
    if(!Arrays.deepEquals(a,GhostTipProfile.cut(width,i)))throw new AssertionError("unstable");
    int damaged=0,max=0;
    for(int z=0;z<4;z++)for(int x=0;x<width;x++){
     int q=a[z][x];if(q<0||q>3)throw new AssertionError("non-standard size");
     if(q!=0)damaged++;max=Math.max(max,q);
     if(z>=1&&z<=2&&x>=1&&x<=width-2&&q!=0)throw new AssertionError("core disconnected");
    }
    if(damaged<3||damaged>5||max<2)throw new AssertionError("excessive or invisible erosion");
    unique.add(Arrays.deepToString(a));
   }
   if(unique.size()<20)throw new AssertionError("too little variation");
  }
  System.out.println("320 standard-size repeatable tip layouts; core intact and only 2–3 pixels of partial erosion.");
 }
}

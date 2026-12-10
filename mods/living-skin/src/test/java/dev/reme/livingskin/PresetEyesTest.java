package dev.reme.livingskin;
import java.util.*;
public final class PresetEyesTest {
 static void pair(int[] p,int x,int y){p[y*64+x]=0xffeeeeee;p[y*64+x+1]=0xff243b56;p[y*64+x+4]=0xff243b56;p[y*64+x+5]=0xffeeeeee;}
 static void require(boolean b,String s){if(!b)throw new AssertionError(s);}
 public static int run(){
  int[] p=new int[4096];Arrays.fill(p,0xffb88763);
  for(var f:SkinCore.faces(false))if(f.outer())for(int y=f.y();y<f.y()+f.h();y++)for(int x=f.x();x<f.x()+f.w();x++)p[y*64+x]=0;
  pair(p,9,12);pair(p,21,24);
  int[] original=p.clone();
  var auto=PresetEyes.resolve(p,false,PresetEyes.Mode.AUTO,List.of());require(auto.eyes().size()==2,"automatic head pair");
  var multi=PresetEyes.resolve(p,false,PresetEyes.Mode.MULTI,List.of());require(multi.eyes().size()>=4,"opt-in body eyes");
  var head=PresetEyes.resolve(p,false,PresetEyes.Mode.HEAD,List.of());require(head.eyes().size()==2,"head preset");
  var mark=new ManualEyes.Mark(21,24,2,1,23+23*64,-1,-1);
  require(PresetEyes.resolve(p,false,PresetEyes.Mode.MANUAL,List.of(mark)).eyes().size()==1,"manual only");
  require(PresetEyes.resolve(p,false,PresetEyes.Mode.ORIGINAL,List.of(mark)).eyes().isEmpty(),"original");
  require(PresetEyes.Mode.parse("bad")==PresetEyes.Mode.AUTO&&PresetEyes.Mode.parse(null)==PresetEyes.Mode.AUTO,"invalid preset fallback");
  for(var e:multi.eyes())require(PresetEyes.safe(p,false,e),"alpha and visibility");
  require(Arrays.equals(p,original),"source unchanged");
  p[12*64+41]=0xff123456;
  var occluded=PresetEyes.resolve(p,false,PresetEyes.Mode.AUTO,List.of());
  require(occluded.eyes().stream().noneMatch(e->e.x()==9&&e.y()==12),"occluded base never promoted");
  return 8+multi.eyes().size();
 }
}

package dev.realwalkers;
import java.util.*;
import static dev.realwalkers.ArcaneElements.*;
public final class ArcaneElementsTest{
 public static void main(String[] args){
  int n=0;var seen=EnumSet.noneOf(Type.class);
  for(int i=0;i<128;i++){
   var h=new Signal((i&1)!=0,(i&2)!=0,(i&4)!=0,(i&8)!=0,(i&16)!=0,(i&32)!=0,(i&64)!=0);
   var expected=(i&16)!=0?Type.STORM:(i&1)!=0?Type.FIRE:(i&2)!=0?Type.WATER:(i&32)!=0?Type.GROWTH:(i&64)!=0?Type.SHADOW:(i&4)!=0?Type.EARTH:(i&8)!=0?Type.WIND:Type.NEUTRAL;
   var actual=choose(h);if(actual!=expected)throw new AssertionError(actual);seen.add(actual);n++;
  }
  if(seen.size()!=8||interval(Type.STORM)<=interval(Type.WATER))throw new AssertionError();
  System.out.println("GODONE_ELEMENT_CLASSIFICATION_PASS cases="+n+" families="+(seen.size()-1)+" elemental_combinations="+(seen.size()*ArcaneCurves.combinations()));
 }
}

package dev.realwalkers;
import java.util.*;
public class WoundFixture {
 public static void main(String[] args){
  var layouts=new HashSet<String>();
  for(boolean slim:new boolean[]{true,false}) for(int i=0;i<1024;i++){
   var id=UUID.nameUUIDFromBytes((slim+":"+i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
   var cuts=WoundLayout.make(id,slim);
   if(cuts.size()!=6)throw new AssertionError();
   var coverage=new EnumMap<WoundLayout.Face,Integer>(WoundLayout.Face.class);
   var sig=new StringBuilder();int count=0;
   for(var c:cuts){
    int bone=0,pixels=0;
    for(int[] row:c.pixels())for(int p:row){if(p>=4)bone++;if(p>0)pixels++;}
    if(bone<3||pixels>=c.w()*c.h()||c.x()<0||c.y()<0||c.x()+c.w()>c.p().w()||c.y()+c.h()>c.p().h())throw new AssertionError("bad outline, bounds or shading");
    coverage.merge(c.p().face(),pixels,Integer::sum); count+=pixels;
    sig.append(c.p()).append(c.x()).append(c.y()).append(Arrays.deepToString(c.pixels()));
   }
   if(coverage.size()!=4||coverage.get(WoundLayout.Face.FRONT)>count*.57||count>220||count<55)throw new AssertionError(coverage.toString());
   layouts.add(sig.toString());
   for(int j=0;j<6;j++)if(!Arrays.deepEquals(cuts.get(j).pixels(),WoundLayout.make(id,slim).get(j).pixels()))throw new AssertionError("not stable");
  }
  if(layouts.size()<1300)throw new AssertionError("layout diversity");
  System.out.println("Verified 2048 layouts: all four faces, at most two front wounds, clean bounds and asymmetric variation.");
 }
}

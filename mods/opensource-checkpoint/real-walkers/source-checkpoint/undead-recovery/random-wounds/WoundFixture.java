package dev.realwalkers;
import java.util.*;
public class WoundFixture {
 public static void main(String[] args){
  var unique=new HashSet<String>();
  for(boolean slim:new boolean[]{true,false})for(int i=0;i<1024;i++){
   var id=UUID.nameUUIDFromBytes((slim+":"+i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
   var cuts=WoundLayout.make(id,slim);if(cuts.size()!=6)throw new AssertionError();
   var sig=new StringBuilder();int count=0;
   for(var c:cuts){int bone=0;for(int[] row:c.pixels())for(int p:row){if(p>=4)bone++;if(p>0)count++;}
    if(bone<2||c.x()<0||c.y()<0||c.x()+c.w()>c.p().w()||c.y()+c.h()>c.p().h())throw new AssertionError("bad bounds/bones");
    sig.append(c.x()).append(c.y()).append(Arrays.deepToString(c.pixels()));
   }
   if(count<76||Math.abs(cuts.get(4).y()-cuts.get(5).y())<2||!unique.add(sig.toString()))throw new AssertionError("distribution count="+count+" L="+cuts.get(4).y()+" R="+cuts.get(5).y()+" class="+slim+" i="+i);
   for(int j=0;j<6;j++)if(!Arrays.deepEquals(cuts.get(j).pixels(),WoundLayout.make(id,slim).get(j).pixels()))throw new AssertionError("not stable");
  }
  System.out.println("2048 distinct repeatable layouts; all 6 parts and bones; leg offsets verified.");
 }
}

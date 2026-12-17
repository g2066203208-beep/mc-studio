package dev.realwalkers;
import static dev.realwalkers.HouseInspectionRules.*;
public final class HouseInspectionRulesTest {
 public static void main(String[] args){
  int cases=0;
  for(var use:Use.values())for(int area=0;area<=15;area++)for(int roof=0;roof<=area;roof++)
  for(int light=0;light<=area;light++)for(int bit=0;bit<64;bit++){
   int bed=bit&1,storage=(bit>>1)&1,door=(bit>>2)&1;
   boolean path=(bit&8)>0,bounded=(bit&16)>0,hazard=(bit&32)>0;
   var survey=new Survey(area,roof,light,bed,storage,door,path,bounded,hazard);
   boolean expected=area>=(use==Use.HOME?8:9)&&roof==area&&
     light*100>=area*(use==Use.HOME?70:85)&&bed>0&&(use==Use.HOME||storage>0)&&door>0&&path&&bounded&&!hazard;
   if(defects(use,survey).isEmpty()!=expected)throw new AssertionError(survey);
   cases++;
  }
  for(int flags=0;flags<8;flags++)if(usableDoor((flags&1)!=0,(flags&2)!=0,(flags&4)!=0)!=(flags==7))throw new AssertionError("door halves and hand-operated lock");
  for(boolean x:new boolean[]{false,true})for(int a=-2;a<=2;a++)for(int z=-2;z<=2;z++)for(int y=-2;y<=2;y++){
   boolean expected=y==0&&Math.abs(a)+Math.abs(z)==1&&(x?z==0:a==0);
   if(doorAxis(x,a,y,z)!=expected)throw new AssertionError("door crossing");
  }
  System.out.println("GODONE_HOUSE_RULES_PASS cases="+cases);
 }
}

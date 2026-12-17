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
  System.out.println("GODONE_HOUSE_RULES_PASS cases="+cases);
 }
}

package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.CapitalCarriageRoutes.*;
public final class CapitalCarriageRoutesSmoke {
  private static void check(boolean ok){if(!ok)throw new AssertionError();}
  public static void main(String[] args){
    var p=new Point(18,18);var east=new Gate("east",new Point(34,18),2);var north=new Gate("north",new Point(18,3),1);
    var south=new Gate("south",new Point(18,34),3);
    Ground land=(x,z)->(x>=0&&x<38&&z>=0&&z<38&&(Math.abs(x-18)<=4||Math.abs(z-18)<=4))?1:0;
    var plan=network(List.of(east,north,south),p,land,3,4);
    check(plan.fullNetwork()&&plan.joins().size()==3);
    for(var j:plan.joins()){
      check(j.route().centers().getLast().equals(p));
      check(j.route().paving().stream().allMatch(a->land.price(a.x(),a.z())==1));
    }
    Ground choke=(x,z)->z==27&&Math.abs(x-18)>2?0:land.price(x,z);
    var narrow=network(List.of(east,north,south),p,choke,3,4);
    check(narrow.blocked().equals(List.of("south"))&&narrow.joins().size()==2);
    // Five-wide straight passages meet at a corner; still reject when the turn has no seven-wide clearance.
    Ground elbow=(x,z)->(z>=2&&z<=6&&x>=0&&x<=12)||(x>=8&&x<=12&&z>=2&&z<=20)||
      (x>=7&&x<=13&&z>=16&&z<=22)?1:0;
    var corner=new Gate("bend",new Point(2,4),0);
    check(network(List.of(corner),new Point(10,19),elbow,2,3).blocked().equals(List.of("bend")));
    System.out.println("carriage clearance, three-way exits, choke and swept turn PASS");
  }
}

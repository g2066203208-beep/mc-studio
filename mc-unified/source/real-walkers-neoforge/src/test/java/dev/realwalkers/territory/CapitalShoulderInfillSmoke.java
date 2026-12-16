package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.CapitalShoulderInfill.*;
public final class CapitalShoulderInfillSmoke {
 static void need(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] a){
  var lots=List.of(new Shoulder("guardhouse",new Rect(816,608,16,16),new Rect(821,608,5,16),Along.NORTH_SOUTH),
                  new Shoulder("workshop",new Rect(800,656,16,16),new Rect(806,656,5,16),Along.NORTH_SOUTH));
  // Actual grade survey found two oak inlays in workshop aisle. They are walkable, not buildable, so retained.
  Set<Point> inlays=Set.of(new Point(806,670),new Point(810,670));
  Ground verified=new Ground(){
   public boolean pedestrian(int x,int z){return x>=821&&x<=825&&z>=605&&z<=626||x>=806&&x<=810&&z>=653&&z<=674;}
   public boolean buildable(int x,int z){return !inlays.contains(new Point(x,z))&&lots.stream().anyMatch(p->p.parcel().contains(x,z));}
  };
  List<Point> line=new ArrayList<>();for(int x=680;x<=857;x++)line.add(new Point(x,632));
  var selected=candidates(lots,verified,line,List.of(),12,6,2,8);
  need(selected.size()==2);
  var choices=new HashMap<String,Candidate>(); for(var s:selected)choices.put(s.plot(),s);
  need(choices.get("guardhouse").footprint().equals(new Rect(826,610,6,12)));
  need(choices.get("guardhouse").front()==Face.WEST&&choices.get("guardhouse").doorstep().equals(new Point(825,615)));
  need(choices.get("workshop").footprint().equals(new Rect(800,658,6,12)));
  need(choices.get("workshop").front()==Face.EAST&&choices.get("workshop").doorstep().equals(new Point(806,663)));
  need(candidates(lots,verified,line,List.of(new Rect(826,614,1,1)),12,6,2,8).size()==1);
  need(candidates(lots,verified,line,List.of(new Rect(806,653,1,2)),12,6,2,8).size()==1);
  need(candidates(lots,verified,List.of(),List.of(),12,6,2,8).isEmpty());
  var eastWest=new Shoulder("side",new Rect(0,0,16,16),new Rect(0,6,16,5),Along.WEST_EAST);
  Ground synthetic=new Ground(){public boolean pedestrian(int x,int z){return true;}public boolean buildable(int x,int z){return true;}};
  var rotated=candidates(List.of(eastWest),synthetic,List.of(new Point(12,20)),List.of(),12,6,2,8);
  need(rotated.size()==1&&rotated.getFirst().front()==Face.SOUTH);
  System.out.println("PASS: both exact verified placements, facility veto, missing route fail-closed, perpendicular-axis siting");
 }
}

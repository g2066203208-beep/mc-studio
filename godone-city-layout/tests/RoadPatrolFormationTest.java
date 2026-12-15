import dev.realwalkers.city.RoadPatrolFormation;
class RoadPatrolFormationTest {
  public static void main(String[] args){
      var forward=RoadPatrolFormation.plan(100,0,200,false,97,96);
      assert !forward.narrow()&&!forward.holdLeader()&&forward.direction()==1;
      var f0=RoadPatrolFormation.slot(forward,0,96);
      var f1=RoadPatrolFormation.slot(forward,1,95);
      assert f0.xOffset()<0&&f1.xOffset()>0&&f0.z()<100&&f1.z()<100;
      var reverse=RoadPatrolFormation.plan(100,200,0,false,103,110);
      assert reverse.direction()==-1&&reverse.holdLeader();
      assert RoadPatrolFormation.slot(reverse,0,105).z()>100;
      var gate=RoadPatrolFormation.plan(193,0,200,false,191,188);
      assert gate.narrow();
      assert RoadPatrolFormation.slot(gate,1,187).xOffset()==0;
      assert RoadPatrolFormation.slot(gate,0,193).speed()==0;
      assert RoadPatrolFormation.plan(500,0,1000,true,498,496).narrow();
      assert RoadPatrolFormation.plan(500,1000,0,true,502,504).narrow();
      System.out.println("Patrol formation checked both travel directions, gate/two bends, two lateral slots, leader holds and catch-up");
  }
}

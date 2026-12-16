package dev.realwalkers.territory;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;
public final class CapitalVergeFacadeSmoke {
  public static void main(String[] args){
    for(var f:Facing.values())for(int s=0;s<12;s++){
      var b=CapitalLaneHouseBlueprint.build(CapitalLaneHouseBlueprint.Kind.STREET_12X6,f,s);
      boolean ns=f==Facing.NORTH||f==Facing.SOUTH;
      if(b.width()!=(ns?12:6)||b.depth()!=(ns?6:12))throw new AssertionError(f);
      var e=b.entrances().getFirst();
      if(e.facing()!=f||b.cells().stream().noneMatch(p->p.pos().equals(e.lowerDoor())&&p.blockState().contains("half=lower")))throw new AssertionError(e);
      for(var a:b.cells()){
        var p=a.pos();
        if(p.x()<0||p.x()>=b.width()||p.z()<0||p.z()>=b.depth()||p.y()<0||p.y()>=b.height())throw new AssertionError(a);
      }
    }
    System.out.println("STREET_12X6 48 facade variants PASS");
  }
}

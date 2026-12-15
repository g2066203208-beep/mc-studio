package dev.realwalkers.city;
public final class CommercialCorridorTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String... args){
   var a=new CityPlanner.Point(0,0);var b=new CityPlanner.Point(0,540);
   var barrier=CommercialCorridor.scout(a,b,48,15000,p->
       new CommercialCorridor.Sample(64,p.z()>=205&&p.z()<=230&&Math.abs(p.x())<24,false));
   check(barrier.state()==CommercialCorridor.State.FOUND&&barrier.points().stream().anyMatch(p->Math.abs(p.x())>=24));
   var wet=CommercialCorridor.scout(a,b,24,15000,p->new CommercialCorridor.Sample(64,p.z()>=205&&p.z()<=230,false));
   check(wet.state()==CommercialCorridor.State.NO_DRY_CORRIDOR&&wet.points().isEmpty());
   java.util.function.Function<CityPlanner.Point,CommercialCorridor.Sample> river=p->
       new CommercialCorridor.Sample(64,p.z()>=205&&p.z()<=211,false);
   var bridge=CommercialCorridor.scout(a,b,24,15000,river,true);
   check(bridge.state()==CommercialCorridor.State.FOUND);
   check(CommercialCorridor.describe(bridge,river).stream().anyMatch(x->x.treatment()==CityTerrainRecognition.Passage.BRIDGE_CANDIDATE));
   java.util.function.Function<CityPlanner.Point,CommercialCorridor.Sample> ocean=p->
       new CommercialCorridor.Sample(64,p.z()>=190&&p.z()<=240,false);
   check(CommercialCorridor.scout(a,b,24,15000,ocean,true).state()==CommercialCorridor.State.NO_DRY_CORRIDOR);
   java.util.function.Function<CityPlanner.Point,CommercialCorridor.Sample> sound=p->
       new CommercialCorridor.Sample(64,p.z()>=196&&p.z()<=220,false);
   var coast=CommercialCorridor.scout(a,b,256,20000,sound,true);
   check(coast.state()==CommercialCorridor.State.FOUND);
   check(CommercialCorridor.describe(coast,sound).stream().anyMatch(x->x.treatment()==CityTerrainRecognition.Passage.BRIDGE_CANDIDATE));
   check(CommercialCorridor.scout(a,b,256,30000,ocean,true).state()!=CommercialCorridor.State.FOUND);
   var budget=CommercialCorridor.scout(a,b,48,32,p->new CommercialCorridor.Sample(64,false,false));
   check(budget.state()==CommercialCorridor.State.BUDGET&&budget.points().isEmpty());
   System.out.println("Commercial corridor: distant detour, unbroken water barrier, bounded search and verified two-bank bridge passed");
 }
}

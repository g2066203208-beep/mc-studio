package dev.realwalkers.wagon;
public final class WagonRollControllerTest{
 public static void main(String[] a){
   assert WagonRollController.relativeImpulsePerMass(0,0,0,1)<0;
   assert WagonRollController.relativeImpulsePerMass(-1.4,0,0,1)>0;
   assert WagonRollController.relativeImpulsePerMass(0,0,0,.8)==0;
   assert WagonRollController.relativeImpulsePerMass(0,1.16,0,1)==0;
   assert WagonRollController.relativeImpulsePerMass(0,.3,.31,1)==0;
   assert WagonRollController.accepted(4,4,.4,.35,.02,.06,.99,.001);
   assert !WagonRollController.accepted(4,3,.4,.35,.02,.06,.99,.001);
   assert !WagonRollController.accepted(4,4,1.5,0,.02,.06,.99,.001);
   assert !WagonRollController.accepted(4,4,0,.35,.02,.06,.99,.001);
   assert !WagonRollController.accepted(4,4,.4,.35,.02,.8,.99,.001);
   System.out.println("PASS limited correct-sign torque and genuine rolling validation gates (pure math).");
 }
}

package dev.realwalkers;
import java.util.*;
public final class DetectiveEvidenceGateTest {
 public static void main(String... args){
  UUID witness=UUID.fromString("0809eae2-2b92-4510-8aff-014d5af1d343"),suspect=UUID.fromString("e562e268-b9a2-4724-8315-991b5addaf04"),other=UUID.fromString("ab975858-b94c-4942-8fba-fd5a6c3c00c6");
  int tested=0;
  for(boolean body:new boolean[]{false,true})for(boolean sample:new boolean[]{false,true})
   for(UUID w:Arrays.asList(null,witness))for(UUID s:Arrays.asList(null,suspect))for(UUID pick:Arrays.asList(null,suspect,other)){
    boolean expected=body&&sample&&w!=null&&s!=null&&s.equals(pick);
    var got=DetectiveEvidenceGate.evaluate(body,w,s,pick,sample);
    if(expected!=(got==DetectiveEvidenceGate.Verdict.FILEABLE))throw new AssertionError("incorrect verdict "+got);
    tested++;
   }
  System.out.println("GODONE_DETECTIVE_GATE_PASS cases="+tested);
 }
}

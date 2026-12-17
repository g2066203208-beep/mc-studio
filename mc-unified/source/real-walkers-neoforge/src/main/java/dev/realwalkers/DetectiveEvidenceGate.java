package dev.realwalkers;
import java.util.UUID;
/** Independent clues must refer to one incident; a wrong conclusion never changes the case. */
public final class DetectiveEvidenceGate{
 public enum Verdict{NO_BODY,NO_WITNESS,WRONG_SUSPECT,NO_SAMPLE,FILEABLE}
 public static Verdict evaluate(boolean nativeBody,UUID witness,UUID statement,UUID selected,boolean sealedSample){
  if(!nativeBody)return Verdict.NO_BODY;
  if(witness==null||statement==null)return Verdict.NO_WITNESS;
  if(!statement.equals(selected))return Verdict.WRONG_SUSPECT;
  return sealedSample?Verdict.FILEABLE:Verdict.NO_SAMPLE;
 }
}

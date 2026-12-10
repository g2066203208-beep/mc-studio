package dev.realwalkers.aquaticorchestra;
import java.util.HashSet;
public class TrumpetFingeringCheck {
    public static void main(String[] args){
        var n=new HashSet<Integer>();for(int b=0;b<TrumpetFingering.bands();b++) for(int mask=0;mask<8;mask++){
            int midi=TrumpetFingering.actual(b,mask);if(TrumpetFingering.has(midi))n.add(midi);
        }
        if(n.size()!=36||TrumpetFingering.actual(0,0)!=58||TrumpetFingering.actual(1,1)!=63||
                TrumpetFingering.actual(0,7)!=52||TrumpetFingering.actual(1,3)!=TrumpetFingering.actual(1,4))throw new AssertionError(n);
        System.out.println("Trumpet: eight masks, 36 playable recorded concert pitches, valve mapping checked.");
    }
}

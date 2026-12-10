package dev.realwalkers.aquaticorchestra;
import java.util.*;
import static dev.realwalkers.aquaticorchestra.SamplerGrid.*;
public class SamplerGridCheck {
    private static void ok(boolean c){if(!c)throw new AssertionError();}
    public static void main(String[] q){
        var cue=new HashSet<Integer>();
        for(int p=0;p<16;p++){
            double vx=x(p)/Z, vy=(y(p)-1.62)/Z;
            ok(ray(0,1.62,0,vx,vy,1)==p);
            ok(ray(0,1.62,0,0,vy,1)==-1);
            ok(ray(0,1.62,0,vx,vy,-1)==-1);
            ok(SamplerGrid.ray(0,1.62,0,vx,(y(p)+STEP*.48-1.62)/Z,1)==-1);
            ok(cue.add(GUIDE[p]));
        }
        ok(new HashSet<>(Arrays.asList(SAMPLES)).size()==16);
        System.out.println("Sampler: all 16 surface rays, real gutters and complete cue order checked.");
    }
}

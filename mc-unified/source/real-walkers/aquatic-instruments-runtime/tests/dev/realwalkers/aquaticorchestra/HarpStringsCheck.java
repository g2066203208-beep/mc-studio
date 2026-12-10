package dev.realwalkers.aquaticorchestra;
import java.util.*;
public class HarpStringsCheck {
    private static void ok(boolean valid){if(!valid)throw new AssertionError();}
    public static void main(String[] args){
        var ns=new HashSet<Integer>();int perhaps=0;
        for(int p=0;p<3;p++){
            for(int j=0;j<HarpStrings.NOTES[p].length;j++){
                double x=HarpStrings.x(p,j);
                ok(HarpStrings.ray(p,0,1.3,0,x/HarpStrings.Z,0,1,-1)==j);
                ok(HarpStrings.ray(p,0,.2,0,x/HarpStrings.Z,0,1,-1)==-1);
                ok(HarpStrings.ray(p,0,1.3,0,0,0,-1,-1)==-1);
                int n=HarpStrings.NOTES[p][j];
                ok(ns.add(n));if(HarpStrings.soft(n))perhaps++;
            }
        }
        ok(ns.size()==22&&perhaps==14);
        var seq=new ArrayList<Integer>();
        HarpStrings.cross(-1,1,seq::add);HarpStrings.cross(1,5,seq::add);
        HarpStrings.cross(5,2,seq::add);HarpStrings.cross(2,2,seq::add);HarpStrings.cross(2,-1,seq::add);
        ok(seq.equals(List.of(1,2,3,4,5,4,3,2)));
        System.out.println("Harp: 22 ray-hit strings, 14 separate dynamic pairs and ordered sweep crossings.");
    }
}

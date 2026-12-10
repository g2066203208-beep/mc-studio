package dev.realwalkers.aquaticorchestra;

import static dev.realwalkers.aquaticorchestra.SaxFingering.Key.*;

public final class SaxFingeringCheck {
    private static int b(SaxFingering.Key... a){int v=0;for(var k:a)v|=k.bit();return v;}
    public static void main(String[] args){
        int lowMain=b(B,A,G,F,E,D), g=b(B,A,G), o=b(OCT);
        int[] reference={
            lowMain|b(LOW_A,LOW_BB,C), lowMain|b(LOW_BB,C), lowMain|b(LOW_B,C),
            lowMain|b(C), lowMain|b(C,CSH), lowMain, lowMain|b(EB),
            g|b(F,E),g|b(F),g|b(E),g,g|b(GSH),b(B,A),b(B,A,SIDE_BB),b(B),b(A),0,
            lowMain|o,lowMain|b(OCT,EB),g|b(OCT,F,E),g|b(OCT,F),g|b(OCT,E),g|o,g|b(OCT,GSH),
            b(OCT,B,A),b(OCT,B,A,SIDE_BB),b(OCT,B),b(OCT,A),o,b(OCT,PALM_D),b(OCT,PALM_D,PALM_EB),
            b(OCT,PALM_D,PALM_EB,SIDE_E),b(OCT,PALM_D,PALM_EB,PALM_F,SIDE_E),b(OCT,FRONT_F,A,HIGH_FSH)
        };
        for(int n=57;n<=90;n++)if(SaxFingering.writtenKeys(n)!=reference[n-57])throw new AssertionError(n);
        int n=0;for(int v=0;v<4;v++)for(int p=SaxChart.lo(v);p<=SaxChart.hi(v);p++){
            if(SaxFingering.keys(v,p)<0)throw new AssertionError(v+":"+p);n++;
        }
        if(SaxFingering.written(0,56)!=58||SaxFingering.written(1,49)!=58||SaxFingering.written(2,44)!=58||SaxFingering.written(3,36)!=57)
            throw new AssertionError("transposing");
        System.out.println("Sax fingering: 34 written notes, "+n+" concert positions; baritone low A, high F# and open C# verified.");
    }
}

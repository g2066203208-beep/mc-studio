package dev.realwalkers.aquaticorchestra;

import static dev.realwalkers.aquaticorchestra.SaxFingering.Key.*;

public final class SaxManualInputCheck {
    private static void eq(int value,int expected){
        if(value!=expected)throw new AssertionError(value+" != "+expected);
    }
    public static void main(String[] args){
        for(int voice=0;voice<4;voice++){
            for(int n=SaxChart.lo(voice);n<=SaxChart.hi(voice);n++){
                int mask=SaxFingering.keys(voice,n);
                eq(SaxFingering.concertForKeys(voice,mask),n);
            }
            eq(SaxFingering.concertForKeys(voice,0),73-(new int[]{2,9,14,21})[voice]);
            eq(SaxFingering.concertForKeys(voice,F.bit()),-1);
        }
        var input=new SaxManualInput();
        eq(input.select(1,B.bit()),-1);                    // first finger is still pending
        eq(input.select(1,B.bit()|A.bit()),-1);            // no accidental B
        eq(input.select(1,B.bit()|A.bit()),60);            // alto written A = concert C
        eq(input.select(1,B.bit()|A.bit()|G.bit()),60);    // hold previous note for one tick
        eq(input.select(1,B.bit()|A.bit()|G.bit()),58);
        eq(input.select(1,F.bit()),58);                    // brief transition holds prior note
        eq(input.select(1,F.bit()),-1);                   // sustained invalid chord is silent
        input.reset();
        eq(input.select(1,0),-1);
        eq(input.select(1,0),64);                         // all-open C sharp is playable
        System.out.println("Sax manual mode: 133 round-trips, open notes, chord debounce and invalid silence verified.");
    }
}

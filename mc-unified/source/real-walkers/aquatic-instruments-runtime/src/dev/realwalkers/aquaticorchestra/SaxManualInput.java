package dev.realwalkers.aquaticorchestra;

/** Treat several fingers landing together as a single chord; no invalid notes. */
final class SaxManualInput {
    private int candidate=-1,settled=-1,ticks;
    void reset(){candidate=settled=-1;ticks=0;}
    int select(int voice,int fingers){
        if(fingers!=candidate){candidate=fingers;ticks=1;}
        else if(ticks<2&&++ticks==2)settled=candidate;
        return settled<0?-1:SaxFingering.concertForKeys(voice,settled);
    }
}

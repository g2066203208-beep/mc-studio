package dev.realwalkers.aquaticorchestra.guitar;

/** A due chord never starts by itself; the server requires a real aim input in its timing window. */
final class GuitarCueGate {
    enum Outcome { WAIT, HIT, MISS }
    static Outcome check(long age,int tick,long laneInput){
        if(age<tick)return Outcome.WAIT;
        if(age<=tick+2L && laneInput<=age && laneInput>=tick-2L)return Outcome.HIT;
        return age>=tick+2L ? Outcome.MISS : Outcome.WAIT;
    }
    private GuitarCueGate() {}
}

package dev.realwalkers.aquaticorchestra;

/** Tempo training grace is generous but a late/early held breath cannot auto-pass another fish. */
final class TrumpetGuide {
    record Cue(int band,int valves,int hold) {}
    private static final Cue[] CUES={
        new Cue(0,0,7),new Cue(1,0,8),new Cue(1,2,6),
        new Cue(0,2,7),new Cue(0,1,6),new Cue(0,0,12)
    };
    static final int ARRIVAL=27, WINDOW=24;
    int index,tick,held;
    private boolean previous,eligible,waitRelease;
    Cue cue(){return index<CUES.length?CUES[index]:null;}
    int count(){return CUES.length;}
    boolean open(){return tick>=ARRIVAL&&tick<ARRIVAL+WINDOW&&!waitRelease;}
    boolean next(int band,int valves,boolean breath){
        var c=cue(); if(c==null)return false;
        if(waitRelease){if(!breath){waitRelease=false;tick=0;previous=false;}return false;}
        ++tick;
        boolean onset=breath&&!previous;
        previous=breath;
        if(onset)eligible=open()&&band==c.band&&valves==c.valves;
        if(breath&&(band!=c.band||valves!=c.valves))eligible=false;
        if(!breath||!eligible||band!=c.band||valves!=c.valves) held=0;
        else if(++held>=c.hold){
            index++;tick=0;held=0;eligible=false;waitRelease=true;return true;
        }
        if(tick>=ARRIVAL+WINDOW && (!breath||!eligible||tick>=ARRIVAL+WINDOW+16)){
            tick=0;held=0;eligible=false;waitRelease=breath;
        }
        return false;
    }
    void interrupt(){ tick=0; held=0; previous=false; eligible=false; waitRelease=true; }
}

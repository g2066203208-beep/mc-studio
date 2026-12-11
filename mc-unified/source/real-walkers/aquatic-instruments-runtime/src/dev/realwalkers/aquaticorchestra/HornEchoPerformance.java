package dev.realwalkers.aquaticorchestra;

/** Horn breathing exercise clock. Player's input, never the guide, requests sound. */
final class HornEchoPerformance {
    enum Result { NONE, FAULT, HIT }
    private static final int START_TOLERANCE=3,END_TOLERANCE=4;
    private final HornEchoGuide.Cue[] notes=HornEchoGuide.cues();
    private int clock=-1,index,hits,held;
    private boolean lastDown,valid;
    int hits(){return hits;}
    HornEchoGuide.Cue next(){return index<notes.length?notes[index]:null;}
    Result tick(int band,int valve,boolean breath){
        ++clock;var q=next();boolean onset=breath&&!lastDown;boolean released=!breath&&lastDown;lastDown=breath;
        if(q==null)return Result.NONE;
        if(onset){
            valid=Math.abs(clock-q.tick())<=START_TOLERANCE&&band==q.band()&&valve==q.rotaryValves();
            held=0;
        }
        if(breath){
            if(band!=q.band()||valve!=q.rotaryValves())valid=false;
            if(valid)held++;
        }
        if(released&&valid){
            int target=q.tick()+q.duration();
            boolean hit=Math.abs(clock-target)<=END_TOLERANCE&&held>=q.duration()-START_TOLERANCE-END_TOLERANCE;
            valid=false;
            if(hit){hits++;index++;return Result.HIT;}
            if(clock>=target-END_TOLERANCE){index++;return Result.FAULT;}
        }
        if(clock>q.tick()+q.duration()+END_TOLERANCE){index++;valid=false;held=0;return Result.FAULT;}
        return Result.NONE;
    }
}

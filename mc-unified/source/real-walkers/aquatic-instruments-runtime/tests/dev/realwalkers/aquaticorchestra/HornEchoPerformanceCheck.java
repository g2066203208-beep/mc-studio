package dev.realwalkers.aquaticorchestra;
public final class HornEchoPerformanceCheck {
    public static void main(String[] args){
        var q=HornEchoGuide.cues()[0];
        var play=new HornEchoPerformance();
        for(int i=0;i<q.duration();i++)if(play.tick(q.band(),q.rotaryValves(),true)!=HornEchoPerformance.Result.NONE)throw new AssertionError();
        if(play.tick(q.band(),q.rotaryValves(),false)!=HornEchoPerformance.Result.HIT||play.hits()!=1)throw new AssertionError();
        var hold=new HornEchoPerformance();
        for(int i=0;i<100;i++)hold.tick(q.band(),q.rotaryValves(),true);
        if(hold.hits()!=0)throw new AssertionError("continuously held key passed");
        var wrong=new HornEchoPerformance();
        for(int i=0;i<q.duration()+5;i++)wrong.tick(q.band(),q.rotaryValves()+1,i<q.duration());
        if(wrong.hits()!=0)throw new AssertionError("wrong valve counted");
        var stage=new HornEchoPerformance();
        if(stage.breathCue()!=HornEchoPerformance.BreathCue.START)throw new AssertionError("first cue isn't ready when countdown ends");
        for(var note:HornEchoGuide.cues()){
            // Keep one release tick between attached notes, as the real mouse requires.
            while(stage.next()==note&&stage.breathCue()==HornEchoPerformance.BreathCue.WAIT)
                stage.tick(note.band(),note.rotaryValves(),false);
            if(stage.breathCue()!=HornEchoPerformance.BreathCue.START)throw new AssertionError("onset not marked");
            stage.tick(note.band(),note.rotaryValves(),true);
            if(stage.breathCue()!=HornEchoPerformance.BreathCue.HOLD)throw new AssertionError("no sustain cue");
            while(stage.breathCue()==HornEchoPerformance.BreathCue.HOLD)
                stage.tick(note.band(),note.rotaryValves(),true);
            if(stage.breathCue()!=HornEchoPerformance.BreathCue.RELEASE)throw new AssertionError("no release cue");
            if(stage.tick(note.band(),note.rotaryValves(),false)!=HornEchoPerformance.Result.HIT)
                throw new AssertionError("release cue did not lead to a hit");
        }
        if(stage.hits()!=10||stage.breathCue()!=HornEchoPerformance.BreathCue.COMPLETE)
            throw new AssertionError("render cue may not change scoring");
        var reset=new HornEchoPerformance();
        reset.tick(q.band(),1,true);
        if(reset.breathCue()!=HornEchoPerformance.BreathCue.RESET)throw new AssertionError("wrong held input must be released");
        System.out.println("HornEchoPerformanceCheck: correct short phrase, static hold and wrong-valve rejection.");
    }
}

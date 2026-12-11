package dev.realwalkers.aquaticorchestra;

import java.util.Objects;

/** Translates actual lip band, rotary valves and breath into independently sampled note commands.
 * The guided score reads the same inputs; it never calls the voice. */
final class HornEchoInput {
    interface Voice {
        void start(String event);
        void stop();
    }
    private final Voice voice;
    private final HornEchoPerformance score;
    private String sounding;
    private boolean mutedUntilRelease;

    HornEchoInput(Voice voice,boolean practice,boolean attackAlreadyDown){
        this.voice=Objects.requireNonNull(voice);
        score=practice?new HornEchoPerformance():null;
        mutedUntilRelease=attackAlreadyDown;
    }
    boolean hasScore(){return score!=null;}
    HornEchoGuide.Cue next(){return score==null?null:score.next();}
    HornEchoPerformance.BreathCue breathCue(){
        return score==null?HornEchoPerformance.BreathCue.COMPLETE:score.breathCue();
    }
    int hits(){return score==null?0:score.hits();}
    HornEchoPerformance.Result tick(int band,int valves,boolean attackDown){
        if(!attackDown)mutedUntilRelease=false;
        boolean breath=attackDown&&!mutedUntilRelease;
        String nextSound=breath?HornEchoGuide.sample(band,valves):null;
        if(!Objects.equals(sounding,nextSound)){
            stopVoice();
            if(nextSound!=null){voice.start(nextSound);sounding=nextSound;}
        }
        return score==null?HornEchoPerformance.Result.NONE:score.tick(band,valves,breath);
    }
    void suspend(){
        stopVoice();
        mutedUntilRelease=true;
        if(score!=null)score.interruptBreath();
    }
    private void stopVoice(){
        if(sounding!=null){voice.stop();sounding=null;}
    }
}

package dev.realwalkers.aquaticorchestra;

/** Original four-bar horn-call practice. All tones refer to the separately recorded concert pitches. */
final class HornEchoGuide {
    // Rounded concert pitches; omit the notably flat seventh partial from this beginner mapping.
    static final int[] OPEN={41,48,53,57,60,65,67,69,72,77};
    static final int LOW=34,HIGH=77;
    static final int BEAT=15; // 80 bpm at 20 Hz
    record Cue(int tick,int band,int rotaryValves,int concertMidi,int duration){}
    private static final Cue[] CUES={
        new Cue(0,2,0,53,30), new Cue(30,3,0,57,15), new Cue(45,4,0,60,15),
        new Cue(60,4,2,59,30), new Cue(90,3,0,57,15),
        new Cue(120,3,1,55,30),new Cue(150,2,0,53,15),new Cue(165,3,0,57,15),
        new Cue(180,4,0,60,30),new Cue(210,2,0,53,15)
    };
    static int pitch(int band,int mask){
        if(band<0||band>=OPEN.length||mask<0||mask>7)throw new IllegalArgumentException("invalid horn fingering");
        return OPEN[band]-((mask&1)!=0?2:0)-((mask&2)!=0?1:0)-((mask&4)!=0?3:0);
    }
    static String sample(int band,int mask){
        int midi=pitch(band,mask);
        return midi>=LOW&&midi<=HIGH?"hornnote.ff."+midi:null;
    }
    static Cue[] cues(){return CUES.clone();}
    private HornEchoGuide(){}
}

package dev.realwalkers.aquaticorchestra;

import java.util.List;

/** Original chromatic rehearsal, not a recording or a score that plays itself. */
public final class SaxChart {
    public static final String[] VOICES={"sop","alt","ten","bar"};
    public static final String[] LABELS={"高音","中音","次中音","上低音"};
    private static final int[] LOW={56,49,44,36},HIGH={88,81,76,69};
    public record Cue(int at,int midi,int duration,int fish,int badge) {
        public int buttons(){return badge<0?1:1+badge/3;}
    }
    public static final List<Cue> CUES=List.of(
        new Cue(58,60,12,3,-1),new Cue(81,63,16,2,0),new Cue(108,65,20,1,2),
        new Cue(138,67,30,0,4),new Cue(184,66,10,3,7),new Cue(207,65,17,2,8),
        new Cue(235,63,12,3,3),new Cue(258,60,18,2,5),new Cue(290,58,28,1,6),
        new Cue(329,61,6,4,-1),new Cue(342,63,4,5,-1),new Cue(353,65,3,6,-1),
        new Cue(371,63,16,2,1),new Cue(398,60,34,0,-1));
    public static int lo(int voice){return LOW[voice];}
    public static int hi(int voice){return HIGH[voice];}
    public static int wrap(int voice){return Math.floorMod(voice,4);}
    public static String sample(int voice,boolean soft,int midi){
        if(voice<0||voice>=4||midi<lo(voice)||midi>hi(voice))throw new IllegalArgumentException("out of recorded range");
        // Baritone uses independently recorded mf for quiet input rather than
        // borrowing neighbouring samples for the two missing pp recordings.
        return "saxnote."+VOICES[voice]+"."+(soft?(voice==3?"m":"p"):"f")+"."+midi;
    }
    /** Returns the exact missing recording, not merely the presence of a registered bank. */
    static String firstMissing(int voice,java.util.function.Predicate<String> available){
        for(int midi=lo(voice);midi<=hi(voice);midi++){
            String loud=sample(voice,false,midi),soft=sample(voice,true,midi);
            if(!available.test(loud))return loud;
            if(!available.test(soft))return soft;
        }
        return null;
    }
    private SaxChart(){}
}

package dev.realwalkers.aquaticorchestra.piano;

import java.util.ArrayList;
import java.util.List;

/** One authored piano score, shared unchanged by grand and electronic. */
public final class PianoChart {
    public static final int MIN=21, MAX=108, LEAD=55, WIDTH=5;
    public static final float FISH_WIDTH=.115f;
    public static final float FISH_DEPTH=.052f;
    public static final float WHOLE_LENGTH=1.12f;
    public enum Duration {
        WHOLE(1), HALF(2), QUARTER(4), EIGHTH(8), SIXTEENTH(16), THIRTY_SECOND(32), SIXTY_FOURTH(64);
        private final int denominator;
        Duration(int denominator){this.denominator=denominator;}
        public int denominator(){return denominator;}
        public int fishIndex(){return Integer.numberOfTrailingZeros(denominator);}
        public float fishLength(){return WHOLE_LENGTH/denominator;}
    }
    public record Cue(int tick,Duration duration,int[] notes) {
        public Cue(int tick,int[] notes){this(tick,Duration.QUARTER,notes);}
    }
    public static final List<Cue> SCORE=List.of(
        new Cue(76,Duration.QUARTER,new int[]{50,62}),new Cue(92,Duration.EIGHTH,new int[]{57,65}),new Cue(108,Duration.QUARTER,new int[]{53,69,74}),
        new Cue(124,Duration.EIGHTH,new int[]{60,72}),new Cue(140,Duration.HALF,new int[]{58,65,77}),new Cue(164,Duration.QUARTER,new int[]{53,62,74}),
        new Cue(181,Duration.EIGHTH,new int[]{57,69}),new Cue(196,Duration.QUARTER,new int[]{52,64,76}),new Cue(212,Duration.EIGHTH,new int[]{55,67,79}),
        new Cue(229,Duration.QUARTER,new int[]{57,69,81}),new Cue(244,Duration.EIGHTH,new int[]{53,65,77}),new Cue(260,Duration.QUARTER,new int[]{50,62,69}),
        new Cue(278,Duration.EIGHTH,new int[]{57,65,74}),new Cue(296,Duration.QUARTER,new int[]{58,65,77}),new Cue(316,Duration.HALF,new int[]{53,62,74}),
        new Cue(341,Duration.WHOLE,new int[]{50,57,62,69}));
    public static final int END=SCORE.getLast().tick()+26;
    private static final List<Integer> WHITE=new ArrayList<>();
    static { for(int m=MIN;m<=MAX;m++)if(natural(m))WHITE.add(m); }
    public static boolean natural(int midi){return switch(midi%12){case 1,3,6,8,10->false;default->true;};}
    public static double pitch(double wi) {
        if(wi<0)return MIN+wi*(WHITE.get(1)-MIN);
        if(wi>=51)return MAX+(wi-51)*(MAX-WHITE.get(50));
        int i=(int)wi;return WHITE.get(i)+(wi-i)*(WHITE.get(i+1)-WHITE.get(i));
    }
    public static double white(double semitone){
        for(int i=0;i<51;i++)if(semitone<=WHITE.get(i+1))
            return i+(semitone-WHITE.get(i))/(WHITE.get(i+1)-WHITE.get(i));
        return 51;
    }
    public static final class Nets {
        public double left=20,right=25;
        public boolean holdL,holdR,glideL,glideR;
        public void step(double lane,boolean l,boolean r) {
            if(holdL&&!l)glideL=true;
            if(holdR&&!r)glideR=true;
            holdL=l;holdR=r;
            double center=white(Math.max(MIN,Math.min(MAX,lane)));
            double goalL=left,goalR=right;
            if(!l&&!r) {
                goalL=clamp(center-WIDTH+.5,0,52-WIDTH*2);goalR=goalL+WIDTH;
            } else if(!l) goalL=clamp(center-(WIDTH-1)*.5,0,right-WIDTH);
            else if(!r) goalR=clamp(center-(WIDTH-1)*.5,left+WIDTH,52-WIDTH);
            left=move(left,goalL);right=move(right,goalR);
            if(right<left+WIDTH)right=left+WIDTH;
            if(l||Math.abs(goalL-left)<.045)glideL=false;
            if(r||Math.abs(goalR-right)<.045)glideR=false;
        }
        public boolean catchNote(int midi){
            return ((holdL||glideL)&&contains(midi,left))||((holdR||glideR)&&contains(midi,right));
        }
        private static boolean contains(int note,double start){
            return note>=pitch(start-.5)-.00001&&note<=pitch(start+WIDTH-.5)+.00001;
        }
        private static double move(double x,double y){return x+clamp((y-x)*.40,-2.6,2.6);}
    }
    public static double clamp(double n,double lo,double hi){return Math.max(lo,Math.min(hi,n));}
    private PianoChart(){}
}

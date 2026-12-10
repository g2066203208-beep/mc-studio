package dev.realwalkers.aquaticorchestra;

/** First three practical tenor-trombone partials, concert pitch. No F attachment. */
final class TromboneSlide {
    private static final int[] HOME={46,53,58}; // Bb2, F3, Bb3
    static final double TRAVEL_DEGREES=27.0;
    private static final double EXTENSION=Math.pow(2,6./12.)-1.;
    static double reach(double yaw){return Math.max(0,Math.min(1,yaw/TRAVEL_DEGREES));}
    static double position(double reach){
        return 1.+12.*Math.log1p(reach*EXTENSION)/Math.log(2.);
    }
    static double reachAt(int slidePosition){
        if(slidePosition<1||slidePosition>7)throw new IllegalArgumentException("slide position");
        return Math.expm1((slidePosition-1)*Math.log(2.)/12.)/EXTENSION;
    }
    static int partial(int p){return Math.clamp(p,0,HOME.length-1);}
    static double note(int p,double reach){return HOME[partial(p)]-(position(reach)-1.);}
    static int sample(double note){return (int)Math.round(note);}
    static float ratio(double note,int recording){return (float)Math.pow(2.,(note-recording)/12.);}
    static String name(int note){
        String[] names={"C","D♭","D","E♭","E","F","G♭","G","A♭","A","B♭","B"};
        return names[Math.floorMod(note,12)]+(note/12-1);
    }
    private TromboneSlide(){}
}

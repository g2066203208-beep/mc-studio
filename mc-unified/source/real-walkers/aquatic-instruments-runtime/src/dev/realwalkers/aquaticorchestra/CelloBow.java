package dev.realwalkers.aquaticorchestra;

/** Bow motion and separately-recorded stopped pitches, ordered by the physical string. */
final class CelloBow {
    static final int[][] MIDI={
        {36,39,42,45,48,51,54,57,60},
        {43,46,49,52,55,58,61,62},
        {50,53,56,59,62,65,68,71,74},
        {57,60,63,66,69,72,75,78,81}
    };
    static final double[] ANGLE={10,3,-4,-11};
    static final String[] STRING={"C","G","D","A"};
    static final double WIDTH=24.0,MIN_MOTION=.34;
    private int idle;
    private float pressure;

    static int string(double relativePitch,int before){
        if(before>=0&&before<4&&Math.abs(relativePitch-ANGLE[before])<=3.95)return before;
        int s=(int)Math.floor((13.5-relativePitch)/7);
        return s>=0&&s<4?s:-1;
    }
    static int finger(int string,int wanted){
        return Math.max(0,Math.min(MIDI[string].length-1,wanted));
    }
    static double rail(double yaw){return Math.max(-WIDTH,Math.min(WIDTH,yaw));}
    boolean bow(boolean contact,int string,double previous,double current){
        double ds=Math.abs(rail(current)-rail(previous));
        if(!contact||string<0){idle=0;pressure=0;return false;}
        if(ds>=MIN_MOTION){
            idle=2;
            pressure=(float)(.24+.43*Math.min(1,ds/5));
            return true;
        }
        if(idle>0){
            idle--;pressure*=.73f;return true;
        }
        pressure=0;return false;
    }
    float pressure(){return pressure;}
    void reset(){idle=0;pressure=0;}
    static String note(int midi){
        return new String[]{"C","D♭","D","E♭","E","F","G♭","G","A♭","A","B♭","B"}[midi%12]+(midi/12-1);
    }
}

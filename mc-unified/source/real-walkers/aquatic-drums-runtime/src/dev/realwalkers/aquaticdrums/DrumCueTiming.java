package dev.realwalkers.aquaticdrums;

/** Integer frame math for an overlapping visual lead without changing impact cadence. */
final class DrumCueTiming {
    static final int INTERVAL=32,FALL=36,HOLD=6,WARM=4,POOL=2;
    private DrumCueTiming(){}
    static long latestToPrepare(long elapsed){ return (elapsed+WARM)/INTERVAL; }
    static long age(long elapsed,long note){ return elapsed-note*INTERVAL; }
    static double remaining(long age){return 1-Math.clamp(age,0,FALL)/(double)FALL;}
    // Heading is measured from the strike point, not from world vertical or the
    // top of the decorative rail. 17 degrees leaves margin in a 55-degree view.
    static double runway(double horizontal,double eyeAbovePad){
        double r=Math.max(horizontal,.2);
        double toward=Math.atan2(eyeAbovePad,r);
        double higher=Math.max(-Math.PI*.48,toward-Math.toRadians(17));
        return Math.clamp(eyeAbovePad-r*Math.tan(higher),.20,.90);
    }
    static long judge(long elapsed){
        if(elapsed<FALL-2)return -1;
        long note=(elapsed-(FALL-2))/INTERVAL;
        return age(elapsed,note)<FALL+HOLD?note:-1;
    }
}

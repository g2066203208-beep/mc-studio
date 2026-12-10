package dev.realwalkers.aquaticorchestra;

import java.util.function.IntConsumer;

/** World-ray string geometry with order-preserving multi-string strokes. */
final class HarpStrings {
    static final int[][] NOTES={
        {28,31,35,38,41,45,48},
        {52,55,59,62,65,72,76,79},
        {83,86,89,93,95,98,101}
    };
    static final int[] SOFT={35,45,48,52,55,59,65,76,79,83,86,89,93,95};
    static final double Z=2.82, SPACING=.265, FLOOR=.69,TALL=2.25;
    static double x(int band,int string){return (string-(NOTES[band].length-1)*.5)*SPACING;}
    static double top(int string){return TALL-.077*string;}
    static int ray(int band,double ox,double oy,double oz,double dx,double dy,double dz,int previous){
        if(dz<.05)return -1;
        double t=(Z-oz)/dz;
        if(t<=0||t>5.5)return -1;
        double xx=ox+t*dx, yy=oy+t*dy;
        if(previous>=0&&previous<NOTES[band].length&&yy>=FLOOR&&yy<=top(previous)
           &&Math.abs(xx-x(band,previous))<SPACING*.61)return previous;
        int k=(int)Math.floor(xx/SPACING+(NOTES[band].length-1)*.5+.5);
        return k>=0&&k<NOTES[band].length&&yy>=FLOOR&&yy<=top(k)?k:-1;
    }
    static void cross(int before,int after,IntConsumer emitted){
        if(after<0||before==after)return;
        if(before<0){emitted.accept(after);return;}
        int step=Integer.signum(after-before);
        for(int i=before+step;;i+=step){
            emitted.accept(i);if(i==after)return;
        }
    }
    static boolean soft(int midi){for(int n:SOFT)if(n==midi)return true;return false;}
    private HarpStrings(){}
}

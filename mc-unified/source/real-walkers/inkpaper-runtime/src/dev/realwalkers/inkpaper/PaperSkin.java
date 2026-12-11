package dev.realwalkers.inkpaper;

import java.util.List;

/** One flat silhouette, two separately authored faces from the vanilla 64x64 skin atlas. */
final class PaperSkin {
    record UV(int u,int v,int w,int h){}
    record Panel(float x,float y,float w,float h,int wear,UV front,UV back){}
    static final int HAT=0,JACKET=1,R_SLEEVE=2,L_SLEEVE=3,R_PANTS=4,L_PANTS=5;
    private static final List<Panel> WIDE=layout(false), SLIM=layout(true);
    static List<Panel> layoutFor(boolean slim){return slim?SLIM:WIDE;}
    private static List<Panel> layout(boolean slim){
        int a=slim?3:4;
        return List.of(p(-4,24,8,8,8,-1,0,0),p(-4,12,8,12,4,-1,16,16),
            p(-4-a,12,a,12,4,-1,40,16),p(4,12,a,12,4,-1,32,48),
            p(-4,0,4,12,4,-1,0,16),p(0,0,4,12,4,-1,16,48),
            p(-4,24,8,8,8,HAT,32,0),p(-4,12,8,12,4,JACKET,16,32),
            p(-4-a,12,a,12,4,R_SLEEVE,40,32),p(4,12,a,12,4,L_SLEEVE,48,48),
            p(-4,0,4,12,4,R_PANTS,0,32),p(0,0,4,12,4,L_PANTS,0,48));
    }
    private static Panel p(int x,int y,int w,int h,int d,int wear,int u,int v){
        return new Panel(x,y,w,h,wear,new UV(u+d,v+d,w,h),new UV(u+2*d+w,v+d,w,h));
    }
    // Local standing plane: no model thickness and no side triangles.
    static final float OVERLAY=.00049f;
    private PaperSkin(){}
}

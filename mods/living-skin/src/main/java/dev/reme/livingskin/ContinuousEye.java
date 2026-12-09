package dev.reme.livingskin;

/**
 * Pure CPU reference compositor for continuous UV eye motion, not yet connected to Minecraft rendering.
 * Author supplies the original open patch, pupil-free backing, pupil RGBA, closed-lid paint and aperture.
 * Coordinates are in original skin texels; renderScale only changes the transient raster density.
 * No geometry, no resampling outside the authored aperture, no invented pupil.
 */
public final class ContinuousEye {
    private ContinuousEye() {}
    public record Pose(double gazeX,double gazeY,double pupilScale,double closure) {
        public Pose {
            if(!Double.isFinite(gazeX)||!Double.isFinite(gazeY)||!Double.isFinite(pupilScale)||!Double.isFinite(closure))
                throw new IllegalArgumentException("non-finite pose");
            pupilScale=clamp(pupilScale,.5,1.5); closure=clamp(closure,0,1);
        }
    }
    public record Patch(int width,int height,int[] open,int[] backing,int[] pupil,int[] lid,boolean[] aperture) {
        public Patch {
            if(width<1||width>16||height<1||height>16)throw new IllegalArgumentException("patch dimensions");
            int n=width*height;
            if(open.length!=n||backing.length!=n||pupil.length!=n||lid.length!=n||aperture.length!=n)
                throw new IllegalArgumentException("layer dimensions");
            open=open.clone();backing=backing.clone();pupil=pupil.clone();lid=lid.clone();aperture=aperture.clone();
            for(int i=0;i<n;i++) {
                if(!aperture[i]&&(pupil[i]>>>24)!=0)throw new IllegalArgumentException("pupil outside aperture");
                if(aperture[i]&&over(backing[i],pupil[i])!=open[i])throw new IllegalArgumentException("neutral reconstruction mismatch "+i);
            }
        }
    }
    private static double clamp(double v,double min,double max){return Math.max(min,Math.min(max,v));}
    private static double smooth(double x){x=clamp(x,0,1);return x*x*(3-2*x);}
    /** Critically damped-like exponential target following with a frame-rate independent time constant. */
    public static double follow(double current,double target,double dt,double tau) {
        if(!Double.isFinite(current)||!Double.isFinite(target)||!Double.isFinite(dt)||!Double.isFinite(tau)||dt<0||tau<=0)
            throw new IllegalArgumentException("invalid time");
        return target+(current-target)*Math.exp(-dt/tau);
    }
    /** Continuous, asymmetric blink envelope; time is seconds, not ticks or a frame number. */
    public static double blink(double elapsed,double closeSeconds,double holdSeconds,double openSeconds) {
        if(!Double.isFinite(elapsed)||!Double.isFinite(closeSeconds)||!Double.isFinite(holdSeconds)||!Double.isFinite(openSeconds)||closeSeconds<=0||holdSeconds<0||openSeconds<=0)
            throw new IllegalArgumentException("blink duration");
        if(elapsed<=0)return 0;
        if(elapsed<closeSeconds)return smooth(elapsed/closeSeconds);
        if(elapsed<=closeSeconds+holdSeconds)return 1;
        return 1-smooth((elapsed-closeSeconds-holdSeconds)/openSeconds);
    }
    /** Straight ARGB source-over, with correct premultiplied computation. */
    static int over(int dst,int src) {
        int sa=src>>>24, da=dst>>>24;
        if(sa==0)return dst;
        if(sa==255||da==0)return src;
        double s=sa/255.0,d=da/255.0*(1-s),a=s+d;
        int out=((int)Math.round(a*255))<<24;
        for(int sh:new int[]{16,8,0})out|=((int)Math.round((((src>>>sh)&255)*s+((dst>>>sh)&255)*d)/a))<<sh;
        return out;
    }
    /** Fractional edge coverage only; never bilinearly blur the original skin palette. */
    static int mix(int a,int b,double t) {
        t=clamp(t,0,1);if(t==0)return a;if(t==1)return b;
        double wa=(a>>>24)*(1-t),wb=(b>>>24)*t,sum=wa+wb;
        if(sum==0)return 0;
        int out=((int)Math.round(sum))<<24;
        for(int sh:new int[]{16,8,0})out|=((int)Math.round((((a>>>sh)&255)*wa+((b>>>sh)&255)*wb)/sum))<<sh;
        return out;
    }
    public static int[] render(Patch p,Pose pose,int scale) {
        if(scale<1||scale>16)throw new IllegalArgumentException("scale");
        int w=p.width,h=p.height,ow=w*scale,oh=h*scale;
        int minX=w,minY=h,maxX=-1,maxY=-1;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)if((p.pupil[y*w+x]>>>24)!=0){
            minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);
        }
        boolean hasPupil=maxX>=0; double cx=(minX+maxX+1)*.5,cy=(minY+maxY+1)*.5;
        int[] out=new int[ow*oh];
        for(int yy=0;yy<oh;yy++)for(int xx=0;xx<ow;xx++){
            double x=(xx+.5)/scale,y=(yy+.5)/scale;int i=(int)y*w+(int)x;
            int color=p.open[i];
            if(p.aperture[i]){
                if(hasPupil && (pose.gazeX!=0||pose.gazeY!=0||pose.pupilScale!=1)){
                    double sx=cx+(x-cx-pose.gazeX)/pose.pupilScale;
                    double sy=cy+(y-cy-pose.gazeY)/pose.pupilScale;
                    int iris=sx>=0&&sx<w&&sy>=0&&sy<h?p.pupil[(int)sy*w+(int)sx]:0;
                    color=over(p.backing[i],iris);
                }
                if(pose.closure>=1)color=p.lid[i];
                else if(pose.closure>0){
                    // Upper lid travels continuously, with a curved edge. Lower lid rises slightly.
                    double u=(x/w)*2-1,curve=.18*(1-u*u)*Math.sin(Math.PI*pose.closure);
                    double upper=h*(pose.closure*.8+curve),lower=h*(1-.2*pose.closure);
                    double coverage=clamp(Math.max(upper-y,y-lower)*scale+.5,0,1);
                    color=mix(color,p.lid[i],coverage);
                }
            }
            out[yy*ow+xx]=color;
        }
        return out;
    }
}

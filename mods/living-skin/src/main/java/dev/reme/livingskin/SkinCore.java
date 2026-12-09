package dev.reme.livingskin;

import java.util.*;
/** Pure Java atlas compositor. Every index is in the original 64x64 UV layout. */
public final class SkinCore {
    public static final int SIDE=64, N=4096;
    public enum Driver { BLINK, IDLE, MOVE, LOOK_X, LOOK_Y, HURT, SLEEP, EYES }
    public record Input(long tick, int seed, double speed, float yaw, float pitch, boolean hurt, boolean sleeping) {}
    public record Region(Driver driver, BitSet mask, List<int[]> frames, int period, int offset) {}
    public record Face(String part, String side, boolean outer, int x,int y,int w,int h) {}
    public static List<Face> faces(boolean slim) {
        List<Face> out=new ArrayList<>(); int a=slim?3:4;
        part(out,"head",0,0,32,0,8,8,8);
        part(out,"body",16,16,16,32,8,12,4);
        part(out,"right_arm",40,16,40,32,a,12,4);
        part(out,"left_arm",32,48,48,48,a,12,4);
        part(out,"right_leg",0,16,0,32,4,12,4);
        part(out,"left_leg",16,48,0,48,4,12,4);
        return List.copyOf(out);
    }
    private static void part(List<Face> out,String n,int x,int y,int ox,int oy,int w,int h,int d) {
        cube(out,n,false,x,y,w,h,d); cube(out,n,true,ox,oy,w,h,d);
    }
    private static void cube(List<Face> out,String n,boolean o,int x,int y,int w,int h,int d) {
        out.add(new Face(n,"top",o,x+d,y,w,d)); out.add(new Face(n,"bottom",o,x+d+w,y,w,d));
        out.add(new Face(n,"right",o,x,y+d,d,h)); out.add(new Face(n,"front",o,x+d,y+d,w,h));
        out.add(new Face(n,"left",o,x+d+w,y+d,d,h)); out.add(new Face(n,"back",o,x+2*d+w,y+d,w,h));
    }
    public static BitSet pixels(Face f) {
        BitSet bits=new BitSet(N);
        for(int y=f.y();y<f.y()+f.h();y++)for(int x=f.x();x<f.x()+f.w();x++) bits.set(y*SIDE+x);
        return bits;
    }
    public static void validate(int[] original,List<Region> regions,boolean slim) {
        if(original.length!=N || regions.size()>128)throw new IllegalArgumentException("bad atlas or region count");
        BitSet allowed=new BitSet(N),base=new BitSet(N),used=new BitSet(N);
        for(Face f:faces(slim)){allowed.or(pixels(f));if(!f.outer())base.or(pixels(f));}
        for(Region r:regions){
            if(r.driver()==null || r.mask().isEmpty() || r.frames().isEmpty() || r.frames().size()>32 || r.period()<1 || r.period()>12000)
                throw new IllegalArgumentException("bad region");
            if(r.driver()==Driver.EYES && r.frames().size()!=7)throw new IllegalArgumentException("EYES needs seven frames: neutral,left,right,up,down,half,closed");
            BitSet invalid=(BitSet)r.mask().clone();invalid.andNot(allowed);
            if(!invalid.isEmpty() || used.intersects(r.mask()))throw new IllegalArgumentException("invalid or overlapping UV mask");
            used.or(r.mask());
            for(int[] frame:r.frames()){
                if(frame.length!=N)throw new IllegalArgumentException("bad frame size");
                for(int i=0;i<N;i++){
                    if(!r.mask().get(i) && frame[i]!=original[i])throw new IllegalArgumentException("frame changes outside mask: "+i);
                    if(base.get(i) && (frame[i]>>>24)!=(original[i]>>>24))throw new IllegalArgumentException("base alpha changed: "+i);
                }
            }
        }
    }
    private static double clamp(double n){return Math.max(0,Math.min(1,n));}
    private static double loop(long t,int period){return (1-Math.cos(2*Math.PI*Math.floorMod(t,period)/period))/2;}
    public static int select(Region r,Input in) {
        long t=in.tick()+r.offset()+Math.floorMod(in.seed(),97);
        // A single region can combine blinking and gaze without overlapping masks.
        // The authored neutral frame is also supplied for unsupported gaze directions.
        if(r.driver()==Driver.EYES){
            if(in.sleeping())return 6;
            long phase=Math.floorMod(t,Math.max(12,r.period()));
            if(phase==1 || phase==4)return 5;
            if(phase==2 || phase==3)return 6;
            double x=Float.isFinite(in.yaw())?in.yaw()/28.0:0;
            double y=Float.isFinite(in.pitch())?in.pitch()/22.0:0;
            if(Math.abs(x)<.55 && Math.abs(y)<.55)return 0;
            if(Math.abs(x)>=Math.abs(y))return x<0?1:2;
            return y<0?3:4;
        }
        double v=switch(r.driver()){
            case BLINK -> {
                if(in.sleeping())yield 1;
                int p=Math.max(12,r.period()); long f=Math.floorMod(t,p);
                yield f<3 ? f/2.0 : f<6 ? (5-f)/2.0 : 0;
            }
            case IDLE -> loop(t,r.period());
            case MOVE -> clamp(in.speed()*8)*loop(t,r.period());
            case LOOK_X -> clamp((in.yaw()+60)/120);
            case LOOK_Y -> clamp((in.pitch()+90)/180);
            case HURT -> in.hurt()?1:0;
            case SLEEP -> in.sleeping()?1:0;
            case EYES -> throw new IllegalStateException("EYES handled by discrete selector");
        };
        return (int)Math.round(clamp(v)*(r.frames().size()-1));
    }
    public static int[] compose(int[] original,List<Region> regions,Input input) {
        int[] out=original.clone();
        for(Region r:regions){
            int[] frame=r.frames().get(select(r,input));
            for(int i=r.mask().nextSetBit(0);i>=0;i=r.mask().nextSetBit(i+1))out[i]=frame[i];
        }
        return out;
    }
}

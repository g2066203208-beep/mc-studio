package dev.reme.livingskin;
import java.util.*;
/** Continuous UV surface displacement: fixed original cube geometry and alpha silhouette. */
public final class SurfaceMotion {
    public enum Kind { HAIR,CLOTH }
    public record Mark(Kind kind,int x,int y,int w,int h){
        public String encode(){return kind+","+x+","+y+","+w+","+h;}
    }
    private SurfaceMotion(){}
    public static List<Mark> parse(String text){
        List<Mark> out=new ArrayList<>();if(text==null||text.isBlank())return out;
        for(String r:text.split(";")){if(out.size()>=24)break;
            try{String[] s=r.split(",");if(s.length==5)out.add(new Mark(Kind.valueOf(s[0]),Integer.parseInt(s[1]),Integer.parseInt(s[2]),Integer.parseInt(s[3]),Integer.parseInt(s[4])));}catch(IllegalArgumentException ignored){}
        }
        return out;
    }
    public static String encode(List<Mark> marks){return String.join(";",marks.stream().map(Mark::encode).toList());}
    public static boolean valid(Mark m,boolean slim){
        return m.kind!=null&&m.x>=0&&m.y>=0&&m.x<64&&m.y<64&&m.w>=2&&m.h>=2&&m.w<=16&&m.h<=16&&m.x+m.w<=64&&m.y+m.h<=64&&
            SkinCore.faces(slim).stream().anyMatch(f->m.x>=f.x()&&m.y>=f.y()&&m.x+m.w<=f.x()+f.w()&&m.y+m.h<=f.y()+f.h());
    }
    private static boolean overlap(int x,int y,int w,int h,int xx,int yy,int ww,int hh){return x<xx+ww&&xx<x+w&&y<yy+hh&&yy<y+h;}
    public static List<Mark> filter(List<Mark> marks,boolean slim,List<AutoEyes.Eye> eyes){
        List<Mark> out=new ArrayList<>();
        for(Mark m:marks){if(!valid(m,slim)||eyes.stream().anyMatch(e->overlap(m.x,m.y,m.w,m.h,e.x(),e.y(),e.patch().width(),e.patch().height())))continue;
            out.removeIf(a->overlap(a.x,a.y,a.w,a.h,m.x,m.y,m.w,m.h));out.add(m);}
        return List.copyOf(out);
    }
    private static double clamp(double v,double lo,double hi){return Math.max(lo,Math.min(hi,v));}
    public static boolean paint(int[] atlas,int[] source,int scale,Mark m,double seconds,double speed,double strength){
        if(scale<1||scale>16||source.length!=4096||atlas.length!=4096*scale*scale||m.x<0||m.y<0||m.w<2||m.h<2||m.w>64-m.x||m.h>64-m.y||!Double.isFinite(seconds)||!Double.isFinite(speed)||!Double.isFinite(strength))return false;
        strength=clamp(strength,0,1);speed=clamp(speed*5,0,1);
        int aw=64*scale;boolean changed=false;
        // Pinned edges, phase gradient, distinct hair and fabric response. No pixel changes outside mark.
        for(int yy=0;yy<m.h*scale;yy++)for(int xx=0;xx<m.w*scale;xx++){
            double x=(xx+.5)/scale,y=(yy+.5)/scale,u=x/m.w,v=y/m.h;
            int orig=source[(m.y+(int)y)*64+m.x+(int)x],c=orig;
            if(strength>0&&xx>=scale&&yy>=scale&&xx<(m.w-1)*scale&&yy<(m.h-1)*scale){
                double envelope=Math.sin(Math.PI*u)*Math.sin(Math.PI*v);
                double amp=strength*(.25+.75*speed)*envelope;
                double phase=seconds*(m.kind==Kind.HAIR?4.0:2.7)+v*5+u*1.4;
                double dx=Math.sin(phase)*amp*(m.kind==Kind.HAIR?1.15:.65),dy=Math.cos(phase+.6)*amp*(m.kind==Kind.HAIR?.28:.65);
                int sx=(int)clamp(x-dx,0,m.w-.0001),sy=(int)clamp(y-dy,0,m.h-.0001);
                int sample=source[(m.y+sy)*64+m.x+sx];
                // Never introduce holes or change any layer's alpha silhouette.
                if((sample>>>24)==(orig>>>24))c=sample;
            }
            int i=(m.y*scale+yy)*aw+m.x*scale+xx;if(atlas[i]!=c){atlas[i]=c;changed=true;}
        }
        return changed;
    }
    /** Deterministic irregular blink clock: same face/layers blink together; other faces have distinct phases. */
    public static double blink(double seconds,int seed){
        if(!Double.isFinite(seconds))return 0;
        double t=seconds+Math.floorMod(seed,5000)/1000.0;
        long cycle=(long)Math.floor(t/6);double local=t-cycle*6;
        long mixed=(cycle*0x9E3779B97F4A7C15L)^((long)seed*0xBF58476D1CE4E5B9L);mixed^=mixed>>>30;mixed*=0xBF58476D1CE4E5B9L;mixed^=mixed>>>27;
        double start=.5+((mixed>>>32)&1023)/1024.0*4.7;
        double a=ContinuousEye.blink(local-start,.08,.025,.16);
        if((mixed&7)==0&&start<4.6)a=Math.max(a,ContinuousEye.blink(local-start-.35,.07,.02,.14));
        return a;
    }
    public static int group(AutoEyes.Eye e,boolean slim){
        return SkinCore.faces(slim).stream().filter(f->e.x()>=f.x()&&e.y()>=f.y()&&e.x()<f.x()+f.w()&&e.y()<f.y()+f.h()).findFirst().map(f->Objects.hash(f.part(),f.side())).orElse(0);
    }
}

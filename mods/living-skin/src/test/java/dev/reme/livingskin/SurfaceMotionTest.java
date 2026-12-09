package dev.reme.livingskin;
import java.util.*;
public final class SurfaceMotionTest {
    public static int run(){
        int[] src=new int[4096];for(int i=0;i<src.length;i++)src[i]=0xff000000|(i*1337&0xffffff);
        var m=new SurfaceMotion.Mark(SurfaceMotion.Kind.HAIR,40,8,8,8);
        if(!SurfaceMotion.valid(m,false)||SurfaceMotion.valid(new SurfaceMotion.Mark(SurfaceMotion.Kind.CLOTH,47,15,3,3),false))throw new AssertionError("UV bounds");
        if(!SurfaceMotion.parse(SurfaceMotion.encode(List.of(m))).equals(List.of(m)))throw new AssertionError("parse");
        int[] atlas=AutoEyes.upscale(src,4),neutral=atlas.clone();boolean moved=false;
        for(int i=0;i<20;i++)moved|=SurfaceMotion.paint(atlas,src,4,m,i*.1,.2,1);
        if(!moved)throw new AssertionError("surface moves");
        for(int i=0;i<atlas.length;i++){int x=i%256/4,y=i/256/4;if((x<=40||x>=47||y<=8||y>=15)&&atlas[i]!=neutral[i])throw new AssertionError("outside/pinned");if((atlas[i]>>>24)!=(neutral[i]>>>24))throw new AssertionError("alpha");}
        SurfaceMotion.paint(atlas,src,4,m,3,.2,0);if(!Arrays.equals(atlas,neutral))throw new AssertionError("restore");
        boolean different=false;
        for(int i=0;i<3000;i++){double a=SurfaceMotion.blink(i*.01,5),b=SurfaceMotion.blink(i*.01,29);if(a<0||a>1||b<0||b>1)throw new AssertionError("blink bounds");different|=a!=b;}
        if(!different)throw new AssertionError("independent clocks");
        return 68540;
    }
}

package dev.reme.livingskin;
import java.util.*;
public final class AutoEyesTest {
    public static int run(){
        int skin=0xffae785a,white=0xfff5f2e9,blue=0xff285891,green=0xff205b39;
        int[] src=new int[4096];Arrays.fill(src,0);
        for(int y=8;y<16;y++)for(int x=8;x<16;x++)src[y*64+x]=skin;
        src[12*64+9]=white;src[12*64+10]=blue;src[12*64+13]=green;src[12*64+14]=white;
        var plan=AutoEyes.plan(src,false);if(plan.eyes().size()!=2)throw new AssertionError(plan);
        int[] atlas=AutoEyes.upscale(src,4),before=atlas.clone();
        for(var e:plan.eyes())AutoEyes.paint(atlas,4,e,new ContinuousEye.Pose(0,0,1,0));
        if(!Arrays.equals(atlas,before))throw new AssertionError("neutral");
        for(var e:plan.eyes())AutoEyes.paint(atlas,4,e,new ContinuousEye.Pose(.5,0,1.2,.3));
        if(Arrays.equals(atlas,before))throw new AssertionError("animation");
        int checks=3;
        for(int i=0;i<atlas.length;i++){
            int x=(i%256)/4,y=(i/256)/4;
            if(y!=12||!(x==9||x==10||x==13||x==14))if(atlas[i]!=before[i])throw new AssertionError("outside mask");
            checks++;
        }
        int[] mask=src.clone();mask[12*64+41]=0xff221133;
        if(!AutoEyes.plan(mask,false).eyes().isEmpty())throw new AssertionError("overlay");
        int[] single=src.clone();single[12*64+14]=skin;
        if(!AutoEyes.plan(single,false).eyes().isEmpty())throw new AssertionError("single unreviewed");
        int[] blank=new int[4096];if(!AutoEyes.plan(blank,true).eyes().isEmpty())throw new AssertionError("blank");
        return checks+3;
    }
}

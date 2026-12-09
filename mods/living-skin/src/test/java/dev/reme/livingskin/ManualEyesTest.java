package dev.reme.livingskin;
import java.util.*;
public final class ManualEyesTest {
    public static int run(){
        int[] s=new int[4096];Arrays.fill(s,0xffab805f);
        s[24*64+21]=0xffeeeeee;s[24*64+22]=0xff223344;
        var m=new ManualEyes.Mark(21,24,2,1,23*64+21,24*64+22,24*64+21);
        if(!ManualEyes.parse(ManualEyes.encode(List.of(m))).equals(List.of(m)))throw new AssertionError("roundtrip");
        var e=ManualEyes.make(s,false,m);if(e==null)throw new AssertionError("body");
        if(ManualEyes.make(s,false,new ManualEyes.Mark(23,24,10,3,0,-1,-1))!=null)throw new AssertionError("cross face");
        var plan=ManualEyes.apply(s,false,new AutoEyes.Plan("unresolved",List.of()),List.of(m,m));
        if(plan.eyes().size()!=1)throw new AssertionError("overlap");
        int[] a=AutoEyes.upscale(s,4);AutoEyes.paint(a,4,e,new ContinuousEye.Pose(.3,0,1,.5));
        for(int i=0;i<a.length;i++){int x=i%256/4,y=i/256/4;if((y!=24||x<21||x>22)&&a[i]!=s[y*64+x])throw new AssertionError("outside");}
        return 65540;
    }
}

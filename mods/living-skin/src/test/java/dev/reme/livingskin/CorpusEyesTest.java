package dev.reme.livingskin;
import java.util.*;
public final class CorpusEyesTest {
    public static int run(){
        var rows=CorpusEyes.records();
        if(rows.size()!=215||rows.stream().filter(r->r.status().equals("animate")).count()!=107||rows.stream().filter(r->r.status().equals("protect")).count()!=24||rows.stream().filter(r->r.status().equals("defer")).count()!=84)throw new AssertionError("batch ledger");
        if(rows.stream().mapToInt(r->r.regions().size()).sum()!=215)throw new AssertionError("region count");
        int[] src=new int[4096];Arrays.fill(src,0xffaa8060);
        src[13*64+9]=0xffeeeeee;src[13*64+10]=0xff993344;
        src[14*64+9]=0xfffafafa;src[14*64+10]=0xffbb5566;
        var row=CorpusEyes.parse("999\t"+"a".repeat(64)+"\tslim\tanimate\t9,13,2,2,11,14:1/0,3/2");
        var plan=CorpusEyes.make(src,row);if(plan.eyes().size()!=1)throw new AssertionError("multicolor pupil");
        var e=plan.eyes().getFirst();if(e.patch().pupil()[1]!=src[13*64+10]||e.patch().pupil()[3]!=src[14*64+10])throw new AssertionError("preserve shades");
        int[] a=AutoEyes.upscale(src,4),original=a.clone();AutoEyes.paint(a,4,e,new ContinuousEye.Pose(0,0,1,0));if(!Arrays.equals(a,original))throw new AssertionError("neutral");
        AutoEyes.paint(a,4,e,new ContinuousEye.Pose(.35,.2,1.2,.35));if(Arrays.equals(a,original))throw new AssertionError("animated");
        for(int i=0;i<a.length;i++){int x=i%256/4,y=i/256/4;if((x<9||x>=11||y<13||y>=15)&&a[i]!=original[i])throw new AssertionError("outside mask");}
        var off=CorpusEyes.parse("1000\t"+"b".repeat(64)+"\tslim\tdefer\tbody-face");if(!CorpusEyes.make(src,off).eyes().isEmpty())throw new AssertionError("defer");
        var outer=CorpusEyes.parse("1001\t"+"c".repeat(64)+"\tslim\tanimate\t42,11,1,2,43,11:");
        src[11*64+42]=src[12*64+42]=0xff000000;src[11*64+43]=0;
        var oe=CorpusEyes.make(src,outer).eyes().getFirst();int[] closed=ContinuousEye.render(oe.patch(),new ContinuousEye.Pose(0,0,1,1),4);if(Arrays.stream(closed).anyMatch(c->c!=0))throw new AssertionError("transparent overlay closes");
        return a.length+8;
    }
}

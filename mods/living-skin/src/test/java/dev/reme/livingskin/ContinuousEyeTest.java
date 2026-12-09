package dev.reme.livingskin;
import java.util.Arrays;
public final class ContinuousEyeTest {
    public static int run(){
        int n=12,bg=0xfff3f0dc,iris=0xff217891,skin=0xffb67e5b,guard=0xff49321d;
        int[] open=new int[n],back=new int[n],pupil=new int[n],lid=new int[n];
        boolean[] mask=new boolean[n];Arrays.fill(open,bg);Arrays.fill(back,bg);Arrays.fill(lid,skin);Arrays.fill(mask,true);
        open[0]=back[0]=guard;mask[0]=false;pupil[5]=iris;open[5]=iris;
        var p=new ContinuousEye.Patch(4,3,open,back,pupil,lid,mask);
        int s=8,w=4*s,checks=0;
        int[] neutral=ContinuousEye.render(p,new ContinuousEye.Pose(0,0,1,0),s);
        int[] closed=ContinuousEye.render(p,new ContinuousEye.Pose(0,0,1,1),s);
        for(int y=0;y<3*s;y++)for(int x=0;x<w;x++){
            int i=(y/s)*4+x/s,j=y*w+x;
            if(neutral[j]!=open[i]||closed[j]!=(mask[i]?skin:guard))throw new AssertionError("neutral/closure");
            checks+=2;
        }
        int[] left=ContinuousEye.render(p,new ContinuousEye.Pose(-.25,0,1,0),s);
        int[] right=ContinuousEye.render(p,new ContinuousEye.Pose(.25,0,1,0),s);
        int[] up=ContinuousEye.render(p,new ContinuousEye.Pose(0,-.25,1,0),s);
        int[] down=ContinuousEye.render(p,new ContinuousEye.Pose(0,.25,1,0),s);
        if(Arrays.equals(left,right)||Arrays.equals(up,down)||Arrays.equals(neutral,left))throw new AssertionError("fractional gaze");
        checks+=3;
        int[] small=ContinuousEye.render(p,new ContinuousEye.Pose(0,0,.5,0),s);
        int[] big=ContinuousEye.render(p,new ContinuousEye.Pose(0,0,1.5,0),s);
        if(Arrays.stream(small).filter(c->c==iris).count()>=Arrays.stream(big).filter(c->c==iris).count())throw new AssertionError("dilation");
        checks++;
        int[] flat=open.clone();flat[5]=bg;var noPupil=new ContinuousEye.Patch(4,3,flat,back,new int[n],lid,mask);
        if(!Arrays.equals(ContinuousEye.render(noPupil,new ContinuousEye.Pose(0,0,1,0),s),ContinuousEye.render(noPupil,new ContinuousEye.Pose(1,-1,1.5,0),s)))throw new AssertionError("invented pupil");
        checks++;
        for(int i=0;i<100;i++){
            double t=i*.004;double v=ContinuousEye.blink(t,.085,.025,.16);
            if(v<0||v>1||!Double.isFinite(v))throw new AssertionError("blink");checks++;
        }
        double a=ContinuousEye.follow(0,1,.1,.075),b=0;
        for(int i=0;i<10;i++)b=ContinuousEye.follow(b,1,.01,.075);
        if(Math.abs(a-b)>1e-12)throw new AssertionError("frame rate independence");
        return checks+1;
    }
}

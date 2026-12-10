package dev.realwalkers.aquaticorchestra;

import java.util.HashSet;
final class TromboneSlideCheck {
    public static void main(String[] ignored){
        var seen=new HashSet<Integer>();
        for(int h=0;h<3;h++)for(int p=1;p<=7;p++){
            double r=TromboneSlide.reachAt(p), n=TromboneSlide.note(h,r);
            if(Math.abs(TromboneSlide.position(r)-p)>1.e-8||Math.abs(n-Math.round(n))>1.e-8)throw new AssertionError("position "+p);
            int file=TromboneSlide.sample(n); seen.add(file);
            if(Math.abs(TromboneSlide.ratio(n,file)-1)>1.e-6)throw new AssertionError("direct sample");
        }
        for(int pitch=40;pitch<=58;pitch++)if(!seen.contains(pitch))throw new AssertionError("missing "+pitch);
        for(int h=0;h<3;h++)for(int i=1;i<101;i++){
            if(TromboneSlide.note(h,i*.01)>=TromboneSlide.note(h,(i-1)*.01))throw new AssertionError("not continuous");
        }
        if(TromboneSlide.reach(-5)!=0||TromboneSlide.reach(60)!=1||TromboneSlide.partial(-1)!=0||TromboneSlide.partial(4)!=2)throw new AssertionError("clamp");
        System.out.println("Trombone 3 partials × 7 slide positions, 19 direct samples, continuous in-layer glide");
    }
}

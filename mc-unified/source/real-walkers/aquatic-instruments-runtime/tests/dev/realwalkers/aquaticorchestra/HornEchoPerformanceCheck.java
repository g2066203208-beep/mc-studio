package dev.realwalkers.aquaticorchestra;
public final class HornEchoPerformanceCheck {
    public static void main(String[] args){
        var q=HornEchoGuide.cues()[0];
        var play=new HornEchoPerformance();
        for(int i=0;i<q.duration();i++)if(play.tick(q.band(),q.rotaryValves(),true)!=HornEchoPerformance.Result.NONE)throw new AssertionError();
        if(play.tick(q.band(),q.rotaryValves(),false)!=HornEchoPerformance.Result.HIT||play.hits()!=1)throw new AssertionError();
        var hold=new HornEchoPerformance();
        for(int i=0;i<100;i++)hold.tick(q.band(),q.rotaryValves(),true);
        if(hold.hits()!=0)throw new AssertionError("continuously held key passed");
        var wrong=new HornEchoPerformance();
        for(int i=0;i<q.duration()+5;i++)wrong.tick(q.band(),q.rotaryValves()+1,i<q.duration());
        if(wrong.hits()!=0)throw new AssertionError("wrong valve counted");
        System.out.println("HornEchoPerformanceCheck: correct short phrase, static hold and wrong-valve rejection.");
    }
}

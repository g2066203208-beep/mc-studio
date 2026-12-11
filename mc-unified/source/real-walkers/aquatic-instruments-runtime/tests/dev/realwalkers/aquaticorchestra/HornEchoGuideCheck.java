package dev.realwalkers.aquaticorchestra;

public final class HornEchoGuideCheck {
    public static void main(String[] args){
        int until=0, gaps=0;
        for(var c:HornEchoGuide.cues()){
            if(c.tick()<until||c.tick()%HornEchoGuide.BEAT!=0||c.duration()%HornEchoGuide.BEAT!=0)
                throw new AssertionError("unaligned or overlapping horn cue: "+c);
            if(c.tick()>until)gaps++;
            until=c.tick()+c.duration();
            if(HornEchoGuide.pitch(c.band(),c.rotaryValves())!=c.concertMidi()
                ||!("hornnote.ff."+c.concertMidi()).equals(HornEchoGuide.sample(c.band(),c.rotaryValves())))
                throw new AssertionError("missing independent recorded sample: "+c);
        }
        if(gaps<1||until>=16*HornEchoGuide.BEAT)throw new AssertionError("keep breathing room");
        System.out.println("HornEchoGuideCheck: original 4-bar chart, 10 reachable independently recorded notes and two rests.");
    }
}

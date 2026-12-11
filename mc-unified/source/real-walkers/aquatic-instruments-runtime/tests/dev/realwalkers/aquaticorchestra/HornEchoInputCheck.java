package dev.realwalkers.aquaticorchestra;
import java.util.*;

public final class HornEchoInputCheck {
    public static void main(String[] args){
        var out=new ArrayList<String>();
        HornEchoInput.Voice voice=new HornEchoInput.Voice(){
            public void start(String e){out.add(e);}
            public void stop(){out.add("stop");}
        };
        var in=new HornEchoInput(voice,false,true);
        in.tick(2,0,true); in.tick(2,0,false);
        in.tick(2,0,true); in.tick(2,0,true);
        in.tick(2,2,true); in.tick(2,2,false);
        in.tick(2,2,true); in.suspend();in.suspend();in.tick(2,2,true);
        in.tick(2,2,false);
        var expected=List.of("hornnote.ff.53","stop","hornnote.ff.52","stop","hornnote.ff.52","stop");
        if(!out.equals(expected))throw new AssertionError(out);
        out.clear();
        var practice=new HornEchoInput(voice,true,false);
        for(int t=0;t<240;t++)practice.tick(2,0,false);
        if(!out.isEmpty()||practice.hits()!=0)throw new AssertionError("guide generated sound or score");
        // Pausing near release stops the real note and must not award a hit on resume.
        var uninterrupted=new HornEchoInput(voice,true,false);
        for(int t=0;t<30;t++)uninterrupted.tick(2,0,true);
        if(uninterrupted.tick(2,0,false)!=HornEchoPerformance.Result.HIT)
            throw new AssertionError("uninterrupted breath should score");
        out.clear();
        var interrupted=new HornEchoInput(voice,true,false);
        for(int t=0;t<30;t++)interrupted.tick(2,0,true);
        interrupted.suspend(); interrupted.suspend();
        if(interrupted.tick(2,0,true)==HornEchoPerformance.Result.HIT||interrupted.hits()!=0)
            throw new AssertionError("interrupted breath scored a phantom hit");
        interrupted.tick(2,0,false);
        interrupted.tick(3,0,true);
        if(!out.equals(List.of("hornnote.ff.53","stop","hornnote.ff.57")))
            throw new AssertionError("voice restarted without button release: "+out);
        System.out.println("HornEchoInputCheck: input-only playback, sample switch, stop, and interrupted breath never scores.");
    }
}

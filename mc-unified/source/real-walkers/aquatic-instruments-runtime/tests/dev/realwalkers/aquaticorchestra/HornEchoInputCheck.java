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
        System.out.println("HornEchoInputCheck: input-only playback, sample switch, stop, and no accidental restart.");
    }
}

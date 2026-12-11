package dev.realwalkers.aquaticorchestra;
public final class TrumpetGuideCheck{
    static void require(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] a){
        var g=new TrumpetGuide();
        for(int t=0;t<35;t++)require(!g.next(0,0,true));
        require(g.index==0); g.interrupt(); g.next(0,0,false);
        for(int i=0;i<g.count();i++){
            for(int t=0;t<27;t++)require(!g.next(0,0,false));
            var c=g.cue();
            require(g.open());require(!g.next(c.band(),c.valves()^1,true));
            g.next(c.band(),c.valves(),false);
            for(int t=1;t<=c.hold();t++)require(g.next(c.band(),c.valves(),true)==(t==c.hold()));
            require(g.index==i+1);
            for(int t=0;t<29;t++)require(!g.next(c.band(),c.valves(),true));
            g.next(c.band(),c.valves(),false);
        }
        require(g.cue()==null);System.out.println("TrumpetGuideCheck: cues, early hold, wrong valve, release, completion OK");
    }
}

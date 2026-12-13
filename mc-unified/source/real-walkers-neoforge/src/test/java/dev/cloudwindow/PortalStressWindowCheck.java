package dev.cloudwindow;

public final class PortalStressWindowCheck {
    private static void check(boolean condition,String label){
        if(!condition)throw new AssertionError(label);
    }
    public static void main(String[] args){
        testOrigin(-60_000_000_000L);
        testOrigin(Long.MAX_VALUE-150_000_000L);
        var w=new PortalStressWindow();
        w.pre(0);
        for(int i=1;i<=99;i++)check(w.pre(i*100_000_000L)==null,"early report");
        var a=w.pre(10_000_000_000L);
        check(a.samples()==100 && a.longestOver50()==100,"first burst");
        var b=w.pre(20_500_000_000L);
        check(b.samples()==1 && b.longestOver50()==101 && b.overHistogram()==1,"cross-window burst");
        w.reset();
        w.reset();
        check(w.pre(-50)==null && w.pre(-50)==null,"reset and duplicate timestamp");
        try {w.pre(-100);throw new AssertionError("backwards accepted");}
        catch(IllegalArgumentException expected){}
        System.out.println("Portal frame timing passed: negative origin, wrap, >2s tail, continuous burst and reset");
    }
    private static void testOrigin(long t){
        var w=new PortalStressWindow();
        check(w.pre(t)==null,"start");
        check(w.pre(t+100_000_000L)==null,"regular interval");
        var s=w.pre(t+10_400_000_000L);
        check(s.elapsedMs()==10400 && s.samples()==2 && s.overHistogram()==1,
            "two valid intervals incl. capped tail");
        check(s.p99BucketMs()==2000 && s.worstUs()==10_300_000L,"cap distinct from exact worst");
    }
}

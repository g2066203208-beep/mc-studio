package dev.cloudwindow;
public final class PortalStressWindowCheck {
    public static void main(String[] args){
        var w=new PortalStressWindow();
        long t=0; w.pre(t);
        for(int i=0;i<300;i++)w.pre(t+=16_000_000L);
        w.pre(t+=220_123_000);w.pre(t+=83_000_000);
        PortalStressWindow.Summary s=null;
        while(s==null)s=w.pre(t+=16_000_000L);
        if(s.worstUs()!=220123||s.over100()!=1||s.over50()!=2||s.longestOver50()!=2
            ||s.p95BucketMs()!=16||s.p99BucketMs()!=16||s.samples()<600)throw new AssertionError(s);
        w.reset(); w.pre(t+100_000_000_000L);
        if(w.pre(t+100_016_000_000L)!=null)throw new AssertionError("menu/disconnect created a synthetic pause");
        System.out.println("PortalStressWindowCheck: 220.123ms spike stays visible when p99 is 16ms; thresholds, runs and reset verified.");
    }
}

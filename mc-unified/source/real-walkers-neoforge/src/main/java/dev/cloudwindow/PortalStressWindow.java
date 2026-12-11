package dev.cloudwindow;

import java.util.Arrays;

/** Fixed-memory summary of frame-start intervals, not a GPU-present or FPS guarantee. */
final class PortalStressWindow {
    static final long PERIOD=10_000_000_000L;
    private static final int MAX_MS=2000;
    private final int[] buckets=new int[MAX_MS+1];
    private long began=-1,worst,previous=-1;
    private int frames,over33,over50,over100,run,maxRun;
    record Summary(long elapsedMs,int samples,int p50BucketMs,int p95BucketMs,int p99BucketMs,
                   long worstUs,int over33,int over50,int over100,int longestOver50) {}
    Summary pre(long now){
        if(previous>=0 && now<previous)throw new IllegalArgumentException("nonmonotonic time");
        if(began<0)began=now;
        if(previous>=0&&now>previous)add(now-previous);
        previous=now;
        if(now-began<PERIOD)return null;
        var result=new Summary((now-began)/1_000_000,frames,p(50),p(95),p(99),
            worst/1000,over33,over50,over100,maxRun);
        // Keep the run and last time across windows so a burst cannot be split and hidden.
        Arrays.fill(buckets,0);frames=over33=over50=over100=0;maxRun=run;worst=0;began=now;
        return result;
    }
    private void add(long ns){
        int bucket=(int)Math.min(MAX_MS,1+(ns-1)/1_000_000);
        buckets[bucket]++;frames++;worst=Math.max(ns,worst);
        if(ns>33_333_333L)over33++;
        if(ns>50_000_000L){over50++;maxRun=Math.max(maxRun,++run);}else run=0;
        if(ns>100_000_000L)over100++;
    }
    private int p(int n){
        if(frames==0)return -1;
        int rank=(int)(((long)frames*n+99)/100),seen=0;
        for(int i=0;i<buckets.length;i++)if((seen+=buckets[i])>=rank)return i;
        throw new IllegalStateException("inconsistent counters");
    }
    void reset(){
        Arrays.fill(buckets,0);began=previous=-1;worst=0;frames=over33=over50=over100=run=maxRun=0;
    }
}

package dev.cloudwindow;

import org.slf4j.LoggerFactory;

/** Optional render-thread CPU timing. No GL synchronization or per-frame logging. */
final class PortalFrameTelemetry {
    private static final boolean ENABLED=Boolean.getBoolean("nativecloud.portalFrameTrace");
    private static final boolean STRESS=Boolean.getBoolean("nativecloud.portalStressTrace");
    private static final PortalStressWindow STRESS_WINDOW=STRESS?new PortalStressWindow():null;
    private static final int CAP=512;
    private static final long AROUND_NS=500_000_000L;
    private static final long[] PRE=new long[CAP], POST=new long[CAP];
    private static final boolean[] DRAWN=new boolean[CAP];
    private static long samples,activatedAt,currentFrame,firstDraw;
    private static String destination;

    static void adopted(String target){
        if(!ENABLED)return;
        activatedAt=System.nanoTime(); firstDraw=0; destination=target;
    }
    static void pre(){
        if(!ENABLED&&!STRESS)return;
        currentFrame=System.nanoTime();
        if(STRESS){
            if(net.minecraft.client.Minecraft.getInstance().level==null)STRESS_WINDOW.reset();
            else{
                var s=STRESS_WINDOW.pre(currentFrame);
                if(s!=null)LoggerFactory.getLogger("native_cloud_scene").info(
                    "NATIVE_SCENE STRESS_TRACE elapsedMs={} samples={} p50BucketMs={} p95BucketMs={} p99BucketMs={} worstUs={} over33={} over50={} over100={} longestOver50={} overHistogram2000Ms={} measured=client_frame_start_intervals",
                    s.elapsedMs(),s.samples(),s.p50BucketMs(),s.p95BucketMs(),s.p99BucketMs(),
                    s.worstUs(),s.over33(),s.over50(),s.over100(),s.longestOver50(),s.overHistogram());
            }
        }
        if(!ENABLED)return;
        // The next slot still contains the oldest sample until the report is complete.
        if(destination!=null && ((firstDraw!=0&&currentFrame>=firstDraw+AROUND_NS)
          ||currentFrame>=activatedAt+8_000_000_000L))report(currentFrame);
        int slot=(int)(samples%CAP);
        PRE[slot]=currentFrame; POST[slot]=0; DRAWN[slot]=false;
    }
    static void submitted(){
        if(!ENABLED||currentFrame==0)return;
        DRAWN[(int)(samples%CAP)]=true;
        if(destination!=null&&firstDraw==0)firstDraw=System.nanoTime();
    }
    static void post(){
        if(!ENABLED||currentFrame==0)return;
        POST[(int)(samples%CAP)]=System.nanoTime();
        samples++; currentFrame=0;
    }
    static void reset(){
        if(STRESS)STRESS_WINDOW.reset();
        if(!ENABLED)return;
        currentFrame=0;samples=0;activatedAt=0;firstDraw=0;destination=null;
    }
    private static void report(long now){
        long previous=0,maxInterval=0,overlap=0,maxRenderCpu=0;
        long until=firstDraw==0?now:firstDraw+AROUND_NS;
        int count=0,preparedFrames=0,intervalCount=0;
        long[] intervals=new long[CAP];
        for(long i=Math.max(0,samples-CAP); i<samples; i++){
            int slot=(int)(i%CAP);
            long start=PRE[slot],end=POST[slot];
            if(end<activatedAt-AROUND_NS||start>until)continue;
            if(previous!=0){
                long gap=start-previous;
                maxInterval=Math.max(maxInterval,gap);
                intervals[intervalCount++]=gap;
                if(previous<=activatedAt&&start>=activatedAt)overlap=gap;
            }
            maxRenderCpu=Math.max(maxRenderCpu,end-start);
            if(DRAWN[slot])preparedFrames++;
            previous=start;
            count++;
        }
        if(previous<=activatedAt&&now>=activatedAt&&previous>0)overlap=now-previous;
        LoggerFactory.getLogger("native_cloud_scene").info(
            "NATIVE_SCENE FRAME_TRACE dimension={} frames={} preparedFrames={} maxIntervalUs={} p95IntervalUs={} p99IntervalUs={} intervalSamples={} adoptIntervalUs={} maxRenderCpuUs={} firstPreparedDrawUs={} measured=CPU_callbacks_not_gpu_present",
            destination,count,preparedFrames,maxInterval/1000,
            quantileUs(intervals,intervalCount,.95),quantileUs(intervals,intervalCount,.99),intervalCount,
            overlap/1000,maxRenderCpu/1000,firstDraw==0?-1:(firstDraw-activatedAt)/1000);
        destination=null;
    }
    static long quantileUs(long[] ns,int count,double p){
        if(count==0)return -1;
        if(count>ns.length||count<0||!Double.isFinite(p)||p<0||p>1)throw new IllegalArgumentException();
        java.util.Arrays.sort(ns,0,count);
        int rank=Math.max(0,(int)Math.ceil(p*count)-1);
        return ns[rank]/1000;
    }
    private PortalFrameTelemetry(){}
}

package dev.cloudwindow;

import org.slf4j.LoggerFactory;

/** Optional render-thread CPU timing. No GL synchronization or per-frame logging. */
final class PortalFrameTelemetry {
    private static final boolean ENABLED=Boolean.getBoolean("nativecloud.portalFrameTrace");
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
        if(!ENABLED)return;
        currentFrame=System.nanoTime();
        int slot=(int)(samples%CAP);
        PRE[slot]=currentFrame; POST[slot]=0; DRAWN[slot]=false;
        if(destination!=null && ((firstDraw!=0&&currentFrame>=firstDraw+AROUND_NS)
          ||currentFrame>=activatedAt+8_000_000_000L))report(currentFrame);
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
        if(!ENABLED)return;
        currentFrame=0;samples=0;activatedAt=0;firstDraw=0;destination=null;
    }
    private static void report(long now){
        long previous=0,maxInterval=0,overlap=0,maxRenderCpu=0;
        long until=firstDraw==0?now:firstDraw+AROUND_NS;
        int count=0,preparedFrames=0;
        for(long i=Math.max(0,samples-CAP); i<samples; i++){
            int slot=(int)(i%CAP);
            long start=PRE[slot],end=POST[slot];
            if(end<activatedAt-AROUND_NS||start>until)continue;
            if(previous!=0){
                long gap=start-previous;
                maxInterval=Math.max(maxInterval,gap);
                if(previous<=activatedAt&&start>=activatedAt)overlap=gap;
            }
            maxRenderCpu=Math.max(maxRenderCpu,end-start);
            if(DRAWN[slot])preparedFrames++;
            previous=start;
            count++;
        }
        if(previous<=activatedAt&&now>=activatedAt&&previous>0)overlap=now-previous;
        LoggerFactory.getLogger("native_cloud_scene").info(
            "NATIVE_SCENE FRAME_TRACE dimension={} frames={} preparedFrames={} maxIntervalUs={} adoptIntervalUs={} maxRenderCpuUs={} firstPreparedDrawUs={} measured=CPU_callbacks_not_gpu_present",
            destination,count,preparedFrames,maxInterval/1000,overlap/1000,maxRenderCpu/1000,firstDraw==0?-1:(firstDraw-activatedAt)/1000);
        destination=null;
    }
    private PortalFrameTelemetry(){}
}

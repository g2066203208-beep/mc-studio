package dev.cloudwindow;

import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Native handoff profiling on the render thread. It cannot change Iris or Sodium behavior. */
public final class PortalSwitchTiming {
    private static final boolean TRACE=Boolean.getBoolean("nativecloud.portalSwitchTrace");
    private static final long CAP=8_000_000_000L;
    private static final Logger LOG=LoggerFactory.getLogger("native_cloud_switch");
    public enum Phase { IRIS_DESTROY, IRIS_PREPARE, SODIUM_WORLD, IRIS_BEGIN_LEVEL, IRIS_SHADOWS, IRIS_TRANSLUCENT, IRIS_FINAL_LEVEL, IRIS_COMPOSITE, IRIS_FINAL_PASS, IRIS_FINAL_GAME, FIRST_TARGET_STAGE, FIRST_PREBUILT_LAYERS }
    private static final long[] START=new long[Phase.values().length];
    private static final boolean[] DONE=new boolean[Phase.values().length];
    private static String target;
    private static long armed;
    static void arm(String dimension){
        if(!TRACE)return;
        target=dimension;armed=System.nanoTime();
        Arrays.fill(START,0);Arrays.fill(DONE,false);
        LOG.info("PORTAL_SWITCH armed dimension={}",dimension);
    }
    public static void begin(Phase phase){
        if(!TRACE||target==null)return;
        long now=System.nanoTime();
        int i=phase.ordinal();
        if(now-armed>CAP||DONE[i]||START[i]!=0)return;
        START[i]=now;
    }
    public static void end(Phase phase){
        if(!TRACE||target==null)return;
        int i=phase.ordinal();long before=START[i];
        if(before==0||DONE[i])return;
        long after=System.nanoTime();
        if(after-armed>CAP)return;
        DONE[i]=true;
        LOG.info("PORTAL_SWITCH dimension={} phase={} startUs={} durationUs={} finishUs={} clock=render_thread_CPU",
            target,phase,(before-armed)/1000,(after-before)/1000,(after-armed)/1000);
    }
    static void mark(Phase phase){
        begin(phase);end(phase);
    }
    static void clear(){target=null;}
    private PortalSwitchTiming(){}
}

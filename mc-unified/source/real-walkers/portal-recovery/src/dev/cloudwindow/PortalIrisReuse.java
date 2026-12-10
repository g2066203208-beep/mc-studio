package dev.cloudwindow;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Lab-only exact-ProgramSet Iris handoff. Nothing is retained on ordinary level changes. */
public final class PortalIrisReuse {
    private static final Logger LOG=LoggerFactory.getLogger("native_cloud_iris_reuse");
    private static final boolean ON=Boolean.getBoolean("nativecloud.irisPortalReuseLab");
    private static final String HEAVEN="angel_cloud_gate:heaven", WORLD="minecraft:overworld";
    private static final String IRIS="net.irisshaders.iris.Iris";
    private static final long TTL=450_000_000L;
    private static final String TEST_PACK="ComplementaryReimagined_r5.10.zip";
    private static Window window;
    private record Window(String source,String target,long clock){}
    private PortalIrisReuse(){}
    static boolean pair(String source,String target){
        return (WORLD.equals(source)&&HEAVEN.equals(target))||(HEAVEN.equals(source)&&WORLD.equals(target));
    }
    static void arm(String source,String target){
        if(ON&&pair(source,target))window=new Window(source,target,System.nanoTime());
    }
    static void clear(){window=null;}

    // Called only from the installed Iris PipelineManager's destruction hook.
    public static boolean movePipeline(Object manager,Map<Object,Object> entries){
        if(!ON||window==null)return false;
        var w=window;
        if(System.nanoTime()-w.clock()>TTL){window=null;return false;}
        Class<?> iris=null;
        try{
            iris=Class.forName(IRIS,false,manager.getClass().getClassLoader());
            Object previous=iris.getField("lastDimension").get(null);
            Object next=iris.getMethod("getCurrentDimension").invoke(null);
            if(!w.source().equals(String.valueOf(previous))||!w.target().equals(String.valueOf(next)))return false;
            // Never let a second call use the same armed switch.
            window=null;
            if(!"1.8.14-beta.1".equals(String.valueOf(iris.getMethod("getVersion").invoke(null)).split("\\+",2)[0])
                ||!TEST_PACK.equals(iris.getMethod("getCurrentPackName").invoke(null)))return refused("different Iris/shaderpack version");
            Object cfg=((Optional<?>)iris.getMethod("getCurrentPack").invoke(null)).orElse(null);
            if(cfg==null||entries.size()!=1||!entries.containsKey(previous)||entries.containsKey(next))
                return refused("unclean pipeline table");
            Method choose=cfg.getClass().getMethod("getProgramSet",previous.getClass());
            Object first=choose.invoke(cfg,previous);
            Object second=choose.invoke(cfg,next);
            if(first==null||first!=second)return refused("dimensions use different compiled ProgramSets");
            Object pipeline=entries.get(previous);
            if(pipeline==null||!"net.irisshaders.iris.pipeline.IrisRenderingPipeline".equals(pipeline.getClass().getName())
                ||pipeline!=manager.getClass().getMethod("getPipelineNullable").invoke(manager))return refused("not the active Iris pipeline");
            Object targets=field(pipeline,"renderTargets").get(pipeline);
            Object shadow=field(pipeline,"shadowRenderTargets").get(pipeline);
            if(targets==null)return refused("target storage is absent");
            Field all=field(targets,"fullClearRequired");
            Field sa=shadow==null?null:field(shadow,"fullClearRequired");
            Class<?> clocks=Class.forName("net.irisshaders.iris.uniforms.SystemTimeUniforms",false,iris.getClassLoader());
            Object counter=clocks.getField("COUNTER").get(null),timer=clocks.getField("TIMER").get(null);
            Method resetCounter=counter.getClass().getMethod("reset");
            Method resetTimer=timer.getClass().getMethod("reset");

            // Reuse programs, not old target contents. Give the native renderer its
            // complete first-frame clears and normal time resets before it draws.
            all.setBoolean(targets,true);
            if(sa!=null)sa.setBoolean(shadow,true);
            resetCounter.invoke(counter);
            resetTimer.invoke(timer);
            // Move this reference instead of duplicating it; ordinary cleanup must destroy it once.
            entries.remove(previous);
            entries.put(next,pipeline);
            LOG.info("PORTAL_IRIS_REUSE retained exact programs source={} destination={} historyClearRequested=true",
                previous,next);
            return true;
        }catch(ReflectiveOperationException|LinkageError|RuntimeException ex){
            window=null;
            Throwable t=ex instanceof InvocationTargetException wrapped&&wrapped.getCause()!=null?wrapped.getCause():ex;
            return refused(t.getClass().getSimpleName());
        }
    }
    private static Field field(Object o,String name) throws ReflectiveOperationException {
        Field f=o.getClass().getDeclaredField(name);
        if(!f.trySetAccessible())throw new IllegalAccessException(name);
        return f;
    }
    private static boolean refused(String why){
        LOG.info("PORTAL_IRIS_REUSE kept original lifecycle: {}",why);
        return false;
    }
}

package dev.cloudwindow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One-way opt-in probe: prepare a native destination renderer before the crossing. */
public final class PortalLevelRendererQa {
    private static final Logger LOG=LoggerFactory.getLogger("portal_native_renderer_qa");
    private static final boolean ACTIVE_PACK_TEST=Boolean.getBoolean("nativecloud.nativeRendererShaderQa");
    private static final String TEST_PACK="ComplementaryReimagined_r5.10.zip";
    private static final boolean ADOPT_DRAWN=Boolean.getBoolean("nativecloud.portalAdoptDrawnRendererQa");
    private static final boolean ENABLED=Boolean.getBoolean("nativecloud.nativeRendererAdoptionQa");
    private static boolean installed;
    private static LevelRenderer original;
    private static Slot prepared,active;
    private static ClientLevel rejected;
    private record Slot(ClientLevel level, LevelRenderer renderer,boolean nativeDraw) {}
    private PortalLevelRendererQa() {}

    public static void installed(){installed=true;}
    static void prepare(Minecraft mc,ClientLevel target){
        if(!ENABLED||!installed||target==mc.level||active!=null&&!SplitAxisFlightQa.SIX_FACES||rejected==target
            ||prepared!=null&&prepared.level()==target)return;
        try {
            if(net.irisshaders.iris.api.v0.IrisApi.getInstance().isShaderPackInUse()
               &&(!ACTIVE_PACK_TEST||!TEST_PACK.equals(net.irisshaders.iris.Iris.getCurrentPackName())))return;
        }catch(LinkageError ignored){}
        discardPrepared();
        var renderer=new LevelRenderer(mc,mc.getEntityRenderDispatcher(),mc.getBlockEntityRenderDispatcher(),mc.renderBuffers());
        try{
            renderer.setLevel(target);
            renderer.onResourceManagerReload(mc.getResourceManager());
            prepared=new Slot(target,renderer,false);
            LOG.info("PORTAL_NATIVE_RENDERER prepared destination={} level={} renderer={}",target.dimension().location(),id(target),id(renderer));
        }catch(RuntimeException|LinkageError incompatible){
            rejected=target;
            dispose(renderer);
            LOG.warn("PORTAL_NATIVE_RENDERER fallback to original renderer",incompatible);
        }finally{
            mc.getEntityRenderDispatcher().setLevel(mc.level);
        }
    }

    static LevelRenderer preparedFor(ClientLevel target){
        return ENABLED&&prepared!=null&&prepared.level()==target?prepared.renderer():null;
    }

    public static boolean activeRenderer(LevelRenderer renderer){return active!=null&&active.renderer()==renderer;}

    /** Replace the speculative renderer only with the same ClientLevel's native preview renderer. */
    static void preferDrawn(Minecraft mc,ClientLevel target){
        if(!ADOPT_DRAWN||!SplitAxisFlightQa.SIX_FACES||preparedFor(target)==null)return;
        var drawn=PortalDestinationIris.takeDrawnRenderer(target);
        if(drawn==null||drawn==mc.levelRenderer)return;
        var spare=prepared;
        prepared=new Slot(target,drawn,true);
        try{dispose(spare.renderer());}
        finally{mc.getEntityRenderDispatcher().setLevel(mc.level);}
        LOG.info("PORTAL_NATIVE_RENDERER retained already-drawn target={} renderer={}",target.dimension().location(),id(drawn));
    }

    static boolean drawsAdoptedTerrain(ClientLevel level,LevelRenderer renderer) {
        return active!=null&&active.nativeDraw&&active.level==level&&active.renderer==renderer&&renderer.countRenderedSections()>0;
    }

    public static LevelRenderer transition(Minecraft mc,LevelRenderer current,ClientLevel target){
        if(!ENABLED)return current;
        if(active!=null&&active.level()==target&&active.renderer()==current)return null;
        var ready=preparedFor(target);
        if(ready!=null&&current!=ready&&(active==null||SplitAxisFlightQa.SIX_FACES)&&SceneClient.wantsRetainedNativeRenderer(target,ready)){
            var previous=active;
            if(previous==null)original=current;
            active=prepared;
            prepared=null;
            if(previous!=null)dispose(previous.renderer());
            LOG.info("PORTAL_NATIVE_RENDERER adopted destination={} level={} renderer={} without setLevel",target.dimension().location(),id(target),id(ready));
            return ready;
        }
        if(active!=null){
            var restore=original;
            var previous=active.renderer();
            original=null;active=null;
            dispose(previous);
            return restore;
        }
        discardPrepared();
        rejected=null;
        return current;
    }
    static void discardPrepared(){var slot=prepared;prepared=null;if(slot!=null)dispose(slot.renderer());}
    static void forget(ClientLevel level){if(preparedFor(level)!=null)discardPrepared();if(rejected==level)rejected=null;}
    private static void dispose(LevelRenderer renderer){
        try{renderer.setLevel(null);}catch(RuntimeException|LinkageError e){LOG.warn("PORTAL_NATIVE_RENDERER unload failed",e);}
        try{renderer.close();}catch(RuntimeException|LinkageError e){LOG.warn("PORTAL_NATIVE_RENDERER close failed",e);}
    }
    private static String id(Object o){return Integer.toHexString(System.identityHashCode(o));}
}

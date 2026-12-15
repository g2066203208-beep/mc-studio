package dev.aeroprobe;

import java.nio.file.*;
import java.util.Locale;
import java.util.concurrent.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid="aeroprobe", value=Dist.CLIENT)
public final class GodoneCityPreviewCapture {
    private static final String DIR=System.getProperty("godone.city.capture.dir");
    private static final Path SURVEY=Path.of(GodoneCitySpectator.innerShot()?"saves/AeronauticsDev/data/godone-villager-inner-wall-v1.json":"saves/AeronauticsDev/data/godone-city-preview-survey-v1.json");
    private static final ExecutorService writer=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"City-preview-frame-writer");t.setDaemon(true);return t;});
    private static final ArrayBlockingQueue<Boolean> slot=new ArrayBlockingQueue<>(2);
    private static long arm=0, start=0, last=0;
    private static int frame=0;
    private static Boolean guiWasHidden;
    private static boolean done=false, failed=false, respawned=false;
    private static String observed;
    private static Object atlasConfig;
    private static final java.util.Map<java.lang.reflect.Field,Boolean> atlasVisibility=new java.util.LinkedHashMap<>();
    private static void hideMinimap() {
        try {
            atlasConfig=Class.forName("dev.tysontheember.embersatlas.client.AtlasClient").getMethod("config").invoke(null);
            for(String name:new String[]{"minimapEnabled","waypointBeams","waypointsInWorld"}){
                var f=atlasConfig.getClass().getField(name);
                atlasVisibility.put(f,f.getBoolean(atlasConfig));
                f.setBoolean(atlasConfig,false);
            }
            System.out.println("GODONE_CITY_CAPTURE HUD_TEMPORARY_HIDE fields="+atlasVisibility.size());
        } catch(ReflectiveOperationException|RuntimeException ignored) {}
    }
    private static void restoreMinimap() {
        for(var entry:atlasVisibility.entrySet()){
            try{entry.getKey().setBoolean(atlasConfig,entry.getValue());}
            catch(ReflectiveOperationException|RuntimeException ignored){}
        }
        atlasVisibility.clear();
    }
    private static int[][] innerFootprint;
    private static long nextReadinessCheck;
    private static int stableChecks;
    private static long allLoadedSince;
    private static boolean sodiumLookedUp;
    private static java.lang.reflect.Method sodiumInstance,sodiumSection,sodiumVisible;
    private static void lookupSodium(){
        if(sodiumLookedUp)return;
        sodiumLookedUp=true;
        try{
            var type=Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
            sodiumInstance=type.getMethod("instanceNullable");
            sodiumSection=type.getMethod("isSectionReady",int.class,int.class,int.class);
            sodiumVisible=type.getMethod("getVisibleChunkCount");
        }catch(ReflectiveOperationException ex){sodiumInstance=null;}
    }
    private static boolean cityTerrainReady(Minecraft mc,long now){
        if(now<nextReadinessCheck)return stableChecks>=3;
        nextReadinessCheck=now+1_000_000_000L;
        try{
            if(innerFootprint==null){
                var p=com.google.gson.JsonParser.parseString(Files.readString(SURVEY)).getAsJsonObject().getAsJsonObject("plan");
                int x=p.get("x").getAsInt(),z=p.get("z").getAsInt();
                innerFootprint=new int[][]{{x>>4,z>>4},{(x+p.get("width").getAsInt()-1)>>4,(z+p.get("depth").getAsInt()-1)>>4}};
            }
            lookupSodium();
            var sodium=sodiumInstance==null?null:sodiumInstance.invoke(null);
            int present=0,rendered=0,expected=0;
            for(int z=innerFootprint[0][1];z<=innerFootprint[1][1];z++)for(int x=innerFootprint[0][0];x<=innerFootprint[1][0];x++){
                expected++;
                if(!mc.level.hasChunk(x,z))continue;
                present++;
                int bx=x*16+8,bz=z*16+8;
                int y=mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,bx,bz)-1;
                if(sodium!=null?(Boolean.TRUE.equals(sodiumSection.invoke(sodium,x,y>>4,z))||Boolean.TRUE.equals(sodiumSection.invoke(sodium,x,(y>>4)-1,z))):
                    mc.levelRenderer.isSectionCompiled(new net.minecraft.core.BlockPos(bx,y,bz)))rendered++;
            }
            int visible=sodium==null?mc.levelRenderer.countRenderedSections():(Integer)sodiumVisible.invoke(sodium);
            if(present==expected&&visible>0){if(allLoadedSince==0)allLoadedSince=now;}else allLoadedSince=0;
            // Capture late diagnostics if this renderer cannot expose the precise surface count.
            // The resulting screenshot still requires visual inspection before delivery.
            boolean lateDiagnostic=allLoadedSince!=0&&now-allLoadedSince>25_000_000_000L;
            System.out.println("GODONE_CITY_CAPTURE TERRAIN loaded="+present+"/"+expected+" rendered="+rendered+" visible="+visible+" lateDiagnostic="+lateDiagnostic);
            if(present==expected&&(rendered*10>=expected*9||lateDiagnostic)&&visible>0)stableChecks++;
            else stableChecks=0;
        }catch(Exception ex){stableChecks=0;}
        return stableChecks>=3;
    }
    @SubscribeEvent public static void groundCameraTilt(RenderFrameEvent.Pre event){
        if(DIR==null||done||failed||start==0||!GodoneCitySpectator.ready)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.screen!=null)return;
        double sec=(System.nanoTime()-start)/1_000_000_000.0;
        if(GodoneCitySpectator.innerShot()||GodoneCitySpectator.foundationShot())return;
        double t=Math.max(0,Math.min(1,(sec-4)/8));
        if(sec>15)t=Math.max(0,Math.min(1,(20-sec)/5));
        double smooth=t*t*(3-2*t);
        float pitch=(float)(5-77*smooth);
        mc.player.setXRot(pitch);
        mc.player.xRotO=pitch;
    }
    @SubscribeEvent public static void afterFrame(RenderFrameEvent.Post e) {
        if(DIR==null) return;
        var mc=Minecraft.getInstance();
        if(Files.isRegularFile(Path.of(DIR,"stop.clean"))) {
            try { Files.delete(Path.of(DIR,"stop.clean")); }
            catch(Exception ex) { return; }
            System.out.println("GODONE_CITY_CAPTURE Native graceful shutdown requested");
            restoreMinimap(); if(guiWasHidden!=null)mc.options.hideGui=guiWasHidden; mc.stop(); return;
        }
        if(done||failed) return;
        String conditions= "game="+(mc.level!=null&&mc.player!=null)+" screen="+(mc.screen==null?"none":mc.screen.getClass().getSimpleName())+" overlay="+(mc.getOverlay()==null?"none":mc.getOverlay().getClass().getSimpleName())+" survey="+Files.isRegularFile(SURVEY);
        if(!conditions.equals(observed)){observed=conditions;System.out.println("GODONE_CITY_CAPTURE STATE "+conditions);}
        if(mc.level==null||mc.player==null||mc.getOverlay()!=null) return;
        if(!respawned&&mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen) {
            respawned=true;
            mc.player.respawn();
            mc.setScreen(null);
            System.out.println("GODONE_CITY_CAPTURE NATIVE_RESPAWN");
            return;
        }
        if(!Files.isRegularFile(SURVEY) || !GodoneCitySpectator.ready) return;
        if(mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) {
            mc.setScreen(null); return;
        }
        if(mc.screen!=null) return;
        long now=System.nanoTime();
        if(GodoneCitySpectator.innerShot()&&!cityTerrainReady(mc,now))return;
        if(arm==0) { hideMinimap(); mc.getToasts().clear(); arm=now; System.out.println("GODONE_CITY_CAPTURE ARM");return; }
        if(now-arm<(GodoneCitySpectator.innerShot()?12_000_000_000L:4_000_000_000L)) return;
        if(start==0) start=now;
        long elapsed=(now-start)/1_000_000L;
        long length=GodoneCitySpectator.innerShot()?1_500:GodoneCitySpectator.foundationShot()?10_000:20_000;
        if(elapsed>=length&&slot.isEmpty()) {
            done=true; if(guiWasHidden!=null)mc.options.hideGui=guiWasHidden; restoreMinimap(); GodoneCitySpectator.complete=true;
            try { Files.writeString(Path.of(DIR,"capture.done"),Integer.toString(frame)); }
            catch(Exception ex) { System.err.println("GODONE_CITY_CAPTURE END_ERROR "+ex); }
            System.out.println("GODONE_CITY_CAPTURE DONE realFrames="+frame);
            return;
        }
        if(elapsed>=length || now-last<90_000_000L||!slot.offer(Boolean.TRUE)) return;
        last=now;
        try {
            int id=frame++;
            var captured=Screenshot.takeScreenshot(mc.getMainRenderTarget());
            writer.submit(()->{
                try(captured) { captured.writeToFile(Path.of(DIR,String.format(Locale.ROOT,"%05d-%05d.png",id,elapsed))); }
                catch(Exception ex) { System.err.println("GODONE_CITY_CAPTURE FRAME_ERROR "+ex); }
                finally { slot.poll(); }
            });
        } catch(RuntimeException ex) {
            slot.poll(); failed=true; System.err.println("GODONE_CITY_CAPTURE READBACK_ERROR "+ex);
        }
    }
}

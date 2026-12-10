package dev.realwalkers;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Optional nearby Veil light. No server block modifications or light-engine rebuilds. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class AngelHaloLight {
    private static final int MAX_LIGHTS=8;
    private static final boolean TRACE=Boolean.getBoolean("realwalkers.angel.traceLight");
    private static final double RANGE_SQR=24*24;
    private static final net.minecraft.client.KeyMapping TOGGLE=new net.minecraft.client.KeyMapping(
        "天使光环动态照明开关",com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
        org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN,"Real Walkers");
    private static boolean enabled=readPreference();
    private static java.nio.file.Path preference(){
        return net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("realwalkers-halo-dynamic-light.txt");
    }
    private static boolean readPreference(){
        if(Boolean.getBoolean("realwalkers.halo.disableDynamicLight"))return false;
        try{return !java.nio.file.Files.exists(preference())||Boolean.parseBoolean(java.nio.file.Files.readString(preference()).strip());}
        catch(java.io.IOException ignored){return true;}
    }
    @EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Controls {
        @SubscribeEvent public static void key(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event){
            event.register(TOGGLE);
        }
    }
    private static final Map<Integer,Active> active=new HashMap<>();
    private static ClientLevel world;
    private static Bridge bridge;
    private static boolean checked;
    private static Method irisInstance,irisUsesShader;
    private static boolean irisChecked,shaderActive;
    private static int lastShaderCheck=Integer.MIN_VALUE;
    public static boolean localTorchFallback(){
        var p=Minecraft.getInstance().player;
        return enabled&&p!=null&&!p.isInvisible()&&AngelPlayerRanks.angelForm(p)&&shaderInUse();
    }
    private static boolean shaderInUse(){
        var p=Minecraft.getInstance().player;
        if(p==null)return false;
        if(!irisChecked){
            irisChecked=true;
            try{
                var iris=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisInstance=iris.getMethod("getInstance");irisUsesShader=iris.getMethod("isShaderPackInUse");
            }catch(ReflectiveOperationException|LinkageError ignored){}
        }
        if(irisUsesShader==null)return false;
        if(lastShaderCheck==Integer.MIN_VALUE||p.tickCount<lastShaderCheck||p.tickCount-lastShaderCheck>=8){
            lastShaderCheck=p.tickCount;
            try{shaderActive=(boolean)irisUsesShader.invoke(irisInstance.invoke(null));}
            catch(ReflectiveOperationException|LinkageError ignored){shaderActive=false;}
        }
        return shaderActive;
    }
    private static int frame;
    private record Bridge(java.lang.reflect.Constructor<?> point,Method renderer,Method rendererLights,Method add,
                          Method color,Method radius,Method brightness,Method position,Method dirty,Method valid,Method free){}
    private static final class Active {
        final Object data,handle;
        double x=Double.NaN,y=Double.NaN,z=Double.NaN;
        int seen;
        Active(Object data,Object handle){this.data=data;this.handle=handle;}
    }
    private static Bridge getBridge(){
        if(checked)return bridge;
        checked=true;
        try{
            var veil=Class.forName("foundry.veil.api.client.render.VeilRenderSystem");
            var point=Class.forName("foundry.veil.api.client.render.light.data.PointLightData");
            var base=Class.forName("foundry.veil.api.client.render.light.data.LightData");
            var handle=Class.forName("foundry.veil.api.client.render.light.renderer.LightRenderHandle");
            var renderer=veil.getMethod("renderer");
            var lights=renderer.getReturnType().getMethod("getLightRenderer");
            bridge=new Bridge(point.getConstructor(),renderer,lights,lights.getReturnType().getMethod("addLight",base),
                point.getMethod("setColor",float.class,float.class,float.class),point.getMethod("setRadius",float.class),
                point.getMethod("setBrightness",float.class),point.getMethod("setPosition",double.class,double.class,double.class),
                handle.getMethod("markDirty"),handle.getMethod("isValid"),handle.getMethod("free"));
        }catch(ReflectiveOperationException|LinkageError ignored){}
        return bridge;
    }
    private static void free(Active light){
        try{if(bridge!=null)bridge.free.invoke(light.handle);}catch(ReflectiveOperationException ignored){}
    }
    private static void reset(ClientLevel newWorld){
        for(var light:active.values())free(light);
        active.clear();world=newWorld;
    }
    static void touch(LivingEntity e,float partial){
        if(!enabled)return;
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||e.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition())>RANGE_SQR)return;
        if(mc.level!=world)reset(mc.level);
        var b=getBridge();
        if(b==null)return;
        try{
            var light=active.get(e.getId());
            if(light!=null&&!(boolean)b.valid.invoke(light.handle)){active.remove(e.getId());light=null;}
            var pos=e.getPosition(partial);
            double x=pos.x,y=pos.y+e.getBbHeight()+.16,z=pos.z;
            if(light==null){
                if(active.size()>=MAX_LIGHTS)return;
                Object renderer=b.renderer.invoke(null);
                if(renderer==null)return;
                Object target=b.rendererLights.invoke(renderer);
                if(target==null)return;
                Object point=b.point.newInstance();
                b.color.invoke(point,1f,.69f,.35f);b.radius.invoke(point,4f);b.brightness.invoke(point,.68f);
                b.position.invoke(point,x,y,z);
                Object handle=b.add.invoke(target,point);
                if(handle==null)return;
                light=new Active(point,handle);active.put(e.getId(),light);
                if(TRACE)com.mojang.logging.LogUtils.getLogger().info("Angel Veil light attached, radius=4, entity={}",e.getId());
            }
            light.seen=frame;
            double dx=light.x-x,dy=light.y-y,dz=light.z-z;
            if(!(dx*dx+dy*dy+dz*dz<.0004)){
                b.position.invoke(light.data,x,y,z);b.dirty.invoke(light.handle);
                light.x=x;light.y=y;light.z=z;
            }
        }catch(ReflectiveOperationException|LinkageError ex){
            reset(mc.level);bridge=null;
            com.mojang.logging.LogUtils.getLogger().warn("Angel optional Veil light unavailable: {}",ex.toString());
        }
    }
    @SubscribeEvent public static void afterSky(RenderLevelStageEvent event){
        if(!enabled||event.getStage()!=RenderLevelStageEvent.Stage.AFTER_SKY)return;
        var mc=Minecraft.getInstance();
        if(mc.level!=world)reset(mc.level);
        frame++;
        active.values().removeIf(light->{if(frame-light.seen<=3)return false;free(light);return true;});
        // The local halo still casts light when the body is hidden in first person.
        var player=mc.player;
        if(player!=null&&!player.isInvisible()&&AngelPlayerRanks.angelForm(player)&&!shaderInUse())
            touch(player,event.getPartialTick().getGameTimeDeltaPartialTick(false));
    }
    @SubscribeEvent public static void cleanup(net.neoforged.neoforge.client.event.ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        if(world!=null&&mc.level!=world)reset(mc.level);
        while(TOGGLE.consumeClick()){
            enabled=!enabled;
            if(!enabled)reset(mc.level);
            try{java.nio.file.Files.writeString(preference(),Boolean.toString(enabled));}
            catch(java.io.IOException ex){com.mojang.logging.LogUtils.getLogger().warn("Halo light preference was not written: {}",ex.toString());}
            if(mc.player!=null)mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("光环动态照明："+(enabled?"开启":"关闭")),true);
        }
    }
}

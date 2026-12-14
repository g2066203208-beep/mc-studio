package dev.realwalkers;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** Uses the existing ETF player's native two-step, two-layer blink pipeline; no replacement of the source atlas. */
final class NpcNativeBlink {
    private static final int CAP=4;
    private static final boolean YES=Boolean.parseBoolean(System.getProperty("godone.nativeEtfEyes","true"));
    private static final boolean PROOF=Boolean.getBoolean("godone.nativeEtfEyesWitness");
    private static final LinkedHashMap<UUID,State> LIVE=new LinkedHashMap<>(8,.75f,true);
    private static final Set<String> MISSING=new HashSet<>();
    private static final Set<UUID> LOGGED=new HashSet<>();
    private static Object activeManager;
    private static Api api;
    private static boolean incompatible;
    private static long lastLoad=Long.MIN_VALUE/4;
    private record State(ResourceLocation carrier,Object key,Object texture,NativeImage owner,Set<ResourceLocation> gpu,Object manager) {}
    private record Api(Method instance,Field playerCache,Field textureCache,Method put,Method remove,Method get,
                       Constructor<?> loaded,Constructor<?> playerTexture,Method key,Field features,Field blinkType,
                       Field finalTexture,Field identifier,Field blink1,Field blink2,Method current) {}
    private NpcNativeBlink(){}
    static ResourceLocation prepare(WalkerPlayerView view,Walker walker){
        if(!YES||incompatible||walker.isZombieAppearance())return null;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.player.distanceToSqr(walker)>18*18)return null;
        String key=walker.assignedSkinKey();
        if(key.length()!=69||!dev.realwalkers.skins.NpcSkinCatalog.validDigest(key.substring(0,64)))return null;
        String digest=key.substring(0,64);
        if(MISSING.contains(digest))return null;
        ResourceLocation carrier=ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/npc_pool/etf/"+digest+".png");
        try{
            if(api==null)api=bind();
            Object manager=api.instance.invoke(null);
            if(activeManager!=manager){clear();activeManager=manager;}
            State state=LIVE.get(walker.getUUID());
            if(state!=null&&state.carrier.equals(carrier)){
                if(PROOF&&LOGGED.size()<32&&!LOGGED.contains(walker.getUUID())){
                    var rendered=(ResourceLocation)api.current.invoke(state.texture,view);
                    if(rendered!=null&&(rendered.equals(api.blink1.get(api.finalTexture.get(state.texture)))||
                            rendered.equals(api.blink2.get(api.finalTexture.get(state.texture))))){
                        LOGGED.add(walker.getUUID());
                        LogUtils.getLogger().info("GODONE_NATIVE_ETF_BLINK npc={} digest={} output={}",walker.getUUID(),digest,rendered);
                    }
                }
                return carrier;
            }
            long t=walker.level().getGameTime();
            if(t-lastLoad<5)return null;
            if(state!=null){LIVE.remove(walker.getUUID());dispose(state);}
            var resource=mc.getResourceManager().getResource(carrier);
            if(resource.isEmpty()){MISSING.add(digest);return null;}
            lastLoad=t;
            NativeImage image;
            try(var in=resource.get().open()){image=NativeImage.read(in);}
            if(image.getWidth()!=64||image.getHeight()!=64){image.close();MISSING.add(digest);return null;}
            Object loaded=api.loaded.newInstance(image,false), etf;
            try{etf=api.playerTexture.newInstance(view,carrier,loaded);}
            catch(ReflectiveOperationException fault){image.close();throw fault;}
            if(!api.features.getBoolean(etf)||api.blinkType.getInt(etf)==0){
                image.close();MISSING.add(digest);return null;
            }
            Object k=api.key.invoke(etf);
            Object tex=api.finalTexture.get(etf);
            var gpu=new HashSet<ResourceLocation>();
            for(var f:List.of(api.identifier,api.blink1,api.blink2)){
                if(f.get(tex) instanceof ResourceLocation rid&&!carrier.equals(rid))gpu.add(rid);
            }
            if(LIVE.size()>=CAP){
                var i=LIVE.entrySet().iterator();State evicted=i.next().getValue();i.remove();dispose(evicted);
            }
            api.put.invoke(api.playerCache.get(manager),k,etf);
            LIVE.put(walker.getUUID(),new State(carrier,k,etf,image,Set.copyOf(gpu),manager));
            if(PROOF)LogUtils.getLogger().info("GODONE_NATIVE_ETF_PROFILE npc={} digest={} type={} textures={}",walker.getUUID(),digest,api.blinkType.getInt(etf),gpu.size());
            return carrier;
        }catch(LinkageError|ReflectiveOperationException|RuntimeException intermittent){
            incompatible=true;clear();
            LogUtils.getLogger().warn("Godone native ETF eyes unavailable; keeping the approved original eye animation",intermittent);
            return null;
        }catch(java.io.IOException badPack){MISSING.add(digest);return null;}
    }
    private static Api bind() throws ReflectiveOperationException{
        String prefix="traben.entity_texture_features.features.";
        Class<?> manager=Class.forName(prefix+"ETFManager"), etf=Class.forName(prefix+"player.ETFPlayerTexture"),
                peer=Class.forName(prefix+"player.ETFPlayerEntity"), loaded=Class.forName(prefix+"player.ETFPlayerTexture$LoadedSkin"),
                texture=Class.forName(prefix+"texture_handlers.ETFTexture");
        Field map=manager.getField("PLAYER_TEXTURE_MAP");Class<?> lru=map.getType();
        Field b1=texture.getDeclaredField("blinkIdentifier"),b2=texture.getDeclaredField("blink2Identifier");
        b1.setAccessible(true);b2.setAccessible(true);
        return new Api(manager.getMethod("getInstance"),map,manager.getField("ETF_TEXTURE_CACHE"),
            lru.getMethod("put",Object.class,Object.class),lru.getMethod("remove",Object.class),lru.getMethod("get",Object.class),
            loaded.getConstructor(NativeImage.class,boolean.class),etf.getConstructor(peer,ResourceLocation.class,loaded),
            etf.getMethod("getKey"),etf.getField("hasFeatures"),etf.getField("blinkType"),etf.getField("etfTextureOfFinalBaseSkin"),
            texture.getField("thisIdentifier"),b1,b2,etf.getMethod("getBaseTextureIdentifierOrNullForVanilla",Player.class));
    }
    private static void dispose(State s){
        try{
            var cache=api.playerCache.get(s.manager);
            if(api.get.invoke(cache,s.key)==s.texture)api.remove.invoke(cache,s.key);
            if(api.textureCache.get(s.manager) instanceof Map<?,?> t)t.remove(s.carrier);
        }catch(ReflectiveOperationException ignored){}
        var tm=Minecraft.getInstance().getTextureManager();
        for(var texture:s.gpu)tm.release(texture);
        s.owner.close();
    }
    static void clear(){for(var s:LIVE.values())dispose(s);LIVE.clear();MISSING.clear();LOGGED.clear();lastLoad=Long.MIN_VALUE/4;}
    @EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    static final class Reload{
        @SubscribeEvent static void register(RegisterClientReloadListenersEvent e){
            e.registerReloadListener((ResourceManagerReloadListener) rm->clear());
        }
    }
}

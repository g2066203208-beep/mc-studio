package dev.reme.livingskin;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.util.*;
import java.nio.file.*;
import java.io.*;
import org.slf4j.Logger;

/** No network requests or skin-file rewriting. Capture vanilla's decoded image before upload. */
@EventBusSubscriber(modid="reme_livingskin",value=Dist.CLIENT)
public final class AutoSkinRuntime {
    private static final Logger LOG=LogUtils.getLogger();
    private static final int SCALE=4,SIDE=64*SCALE,MAX_ACTIVE=16;
    private static final Map<AbstractTexture,int[]> CAPTURE=Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ResourceLocation,int[]> DEFAULTS=new HashMap<>();
    private static final Map<int[],String> HASHES=new WeakHashMap<>();
    private static final Map<UUID,Entry> ACTIVE=new HashMap<>();
    private static final Map<String,AutoEyes.Plan> PLANS=new LinkedHashMap<>(128,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,AutoEyes.Plan> e){return size()>256;}
    };
    private static final List<ResourceLocation> RETIRED=new ArrayList<>();
    private static Object world;
    private static Properties settings=new Properties();
    private static long nextConfig;
    private static long serial;
    private static boolean inspectRaw;
    public record Snapshot(int[] pixels,boolean slim,String hash,AutoEyes.Plan plan,List<SurfaceMotion.Mark> surfaces){}

    private static final boolean OTHER_RENDERER=ModList.get().isLoaded("entity_model_features")||ModList.get().isLoaded("entity_texture_features")||ModList.get().isLoaded("skinlayers3d");
    private static final class Entry {
        final int[] source;final String hash;final PlayerSkin.Model model;final ResourceLocation input;final AutoEyes.Plan plan;
        final int[] atlas;final ResourceLocation output;final DynamicTexture texture;
        final List<SurfaceMotion.Mark> surfaces;final int[] eyeSeeds;final double[] eyeClosure;boolean witnessed;
        long seen,last,disabled=-1;double gx,gy,dilation=1,closure=-1,prevX=Double.NaN,prevY,prevScale;
        Entry(int[] src,PlayerSkin skin,AutoEyes.Plan p,List<SurfaceMotion.Mark> sm,DynamicTexture t,ResourceLocation out,int[] a,UUID uuid){
            source=src;hash=hash(src);model=skin.model();input=skin.texture();plan=p;texture=t;output=out;atlas=a;surfaces=sm;eyeSeeds=new int[p.eyes().size()];eyeClosure=new double[p.eyes().size()];Arrays.fill(eyeClosure,-1);
            for(int i=0;i<eyeSeeds.length;i++)eyeSeeds[i]=uuid.hashCode()^SurfaceMotion.group(p.eyes().get(i),model==PlayerSkin.Model.SLIM);
        }
    }
    private AutoSkinRuntime(){}
    public static void capture(AbstractTexture owner,NativeImage image){
        if(image==null||image.getWidth()!=64||image.getHeight()!=64)return;
        try{int[] a=new int[4096];for(int i=0;i<a.length;i++)a[i]=swap(image.getPixelRGBA(i%64,i/64));CAPTURE.put(owner,a);}
        catch(RuntimeException ignored){}
    }
    private static int swap(int c){return (c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255);}
    private static String hash(int[] pixels){return HASHES.computeIfAbsent(pixels,AutoEyes::fingerprint);}
    private static long disabled(AutoEyes.Plan plan,String hash,UUID uuid){
        long flags=0;
        for(int i=0;i<plan.eyes().size();i++){
            AutoEyes.Eye e=plan.eyes().get(i);String key=".eye."+e.x()+"_"+e.y()+".enabled";
            if(!setting("skin."+hash+key,true)||!setting("player."+uuid+key,true))flags|=1L<<i;
        }
        return flags;
    }
    private static void invalidatePlans(){PLANS.clear();for(Entry e:ACTIVE.values())retire(e);ACTIVE.clear();}
    private static String markKey(String hash,boolean slim){return "marks."+hash+"."+(slim?"slim":"wide");}
    private static String presetKey(String hash,boolean slim){return "preset."+hash+"."+(slim?"slim":"wide");}
    private static PresetEyes.Mode preset(String hash,boolean slim){return PresetEyes.Mode.parse(settings.getProperty(presetKey(hash,slim)));}
    public static PresetEyes.Mode preset(Snapshot s){return preset(s.hash,s.slim);}
    public static boolean setPreset(Snapshot s,PresetEyes.Mode mode){return persist(presetKey(s.hash,s.slim),mode.name());}
    private static AutoEyes.Plan plan(int[] src,boolean slim,String hash){
        PresetEyes.Mode mode=preset(hash,slim);
        return PLANS.computeIfAbsent(hash+"|"+slim+"|"+mode,k->PresetEyes.resolve(src,slim,mode,ManualEyes.parse(settings.getProperty(markKey(hash,slim)))));
    }
    public static Snapshot inspect(AbstractClientPlayer player){
        Minecraft mc=Minecraft.getInstance();inspectRaw=true;
        try{PlayerSkin skin=player.getSkin();int[] src=source(mc,skin.texture());if(src==null)return null;boolean slim=skin.model()==PlayerSkin.Model.SLIM;String h=hash(src);AutoEyes.Plan p=plan(src,slim,h);return new Snapshot(src.clone(),slim,h,p,surfaces(h,slim,p));}
        finally{inspectRaw=false;}
    }
    public static boolean option(String key){return setting(key,true);}
    private static boolean persist(String key,String value){
        Minecraft mc=Minecraft.getInstance();Path path=mc.gameDirectory.toPath().resolve("config/reme_livingskin/auto.properties");
        Properties next=new Properties();next.putAll(settings);next.setProperty(key,value);
        try{Files.createDirectories(path.getParent());Path temp=Files.createTempFile(path.getParent(),"living-skin-",".tmp");
            try{try(var out=Files.newOutputStream(temp)){next.store(out,"Living Skin local settings");}
                try{Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}
            }finally{Files.deleteIfExists(temp);}
            settings=next;invalidatePlans();return true;
        }catch(IOException e){LOG.warn("Living Skin configuration write failed",e);return false;}
    }
    public static boolean setOption(String key,boolean on){return persist(key,Boolean.toString(on));}
    public static boolean addMark(Snapshot s,ManualEyes.Mark m){
        String key=markKey(s.hash,s.slim);var marks=ManualEyes.parse(settings.getProperty(key));var eye=ManualEyes.make(s.pixels,s.slim,m);if(marks.size()>=24||eye==null||!PresetEyes.safe(s.pixels,s.slim,eye))return false;marks.add(m);return persist(key,ManualEyes.encode(marks));
    }
    public static boolean undoMark(Snapshot s){
        String key=markKey(s.hash,s.slim);var marks=ManualEyes.parse(settings.getProperty(key));if(marks.isEmpty())return false;marks.removeLast();return persist(key,ManualEyes.encode(marks));
    }
    private static String surfaceKey(String hash,boolean slim){return "surfaces."+hash+"."+(slim?"slim":"wide");}
    private static List<SurfaceMotion.Mark> surfaces(String hash,boolean slim,AutoEyes.Plan plan){if(preset(hash,slim)==PresetEyes.Mode.ORIGINAL)return List.of();return SurfaceMotion.filter(SurfaceMotion.parse(settings.getProperty(surfaceKey(hash,slim))),slim,plan.eyes());}
    public static boolean addSurface(Snapshot s,SurfaceMotion.Mark m){
        String key=surfaceKey(s.hash,s.slim);var list=SurfaceMotion.parse(settings.getProperty(key));if(list.size()>=24||!SurfaceMotion.valid(m,s.slim)||SurfaceMotion.filter(List.of(m),s.slim,s.plan.eyes()).isEmpty())return false;
        list.add(m);return persist(key,SurfaceMotion.encode(list));
    }
    public static boolean undoSurface(Snapshot s){String key=surfaceKey(s.hash,s.slim);var list=SurfaceMotion.parse(settings.getProperty(key));if(list.isEmpty())return false;list.removeLast();return persist(key,SurfaceMotion.encode(list));}
    public static boolean clearSurfaces(Snapshot s){return persist(surfaceKey(s.hash,s.slim),"");}
    public static boolean surfaceEnabled(UUID uuid,String hash,SurfaceMotion.Mark m){
        String key=".surface."+m.x()+"_"+m.y()+".enabled";return setting("player."+uuid+key,true)&&setting("skin."+hash+key,true);
    }
    public static boolean clearMarks(Snapshot s){return persist(markKey(s.hash,s.slim),"");}
    private static boolean setting(String key,boolean fallback){return Boolean.parseBoolean(settings.getProperty(key,Boolean.toString(fallback)));}
    private static boolean enabled(AbstractClientPlayer p,Minecraft mc){
        return setting("enabled",true)&&(p==mc.player||setting("remote",true))&&setting("player."+p.getUUID()+".enabled",true);
    }
    private static void config(Minecraft mc,long now){
        if(now<nextConfig)return;nextConfig=now+2_000_000_000L;
        Path path=mc.gameDirectory.toPath().resolve("config/reme_livingskin/auto.properties");
        try{
            if(!Files.exists(path)){Files.createDirectories(path.getParent());Files.writeString(path,"# REME Living Skin automatic renderer\nenabled=true\nremote=true\n# player.<UUID>.enabled=false\n# skin.<fingerprint>.enabled=false\n",StandardOpenOption.CREATE_NEW);}
            Properties next=new Properties();try(var in=Files.newInputStream(path)){next.load(in);}if(!next.equals(settings)){settings=next;invalidatePlans();}
        }catch(IOException ignored){}
    }
    private static int[] source(Minecraft mc,ResourceLocation id){
        AbstractTexture texture=mc.getTextureManager().getTexture(id,null);
        if(texture!=null){int[] a=CAPTURE.get(texture);if(a!=null)return a;}
        // Vanilla default player skin resources (including Alex/Steve); no arbitrary resource paths.
        if(!id.getNamespace().equals("minecraft")||!id.getPath().startsWith("textures/entity/player/"))return null;
        if(DEFAULTS.containsKey(id))return DEFAULTS.get(id);
        try(var in=mc.getResourceManager().open(id);var image=NativeImage.read(in)){
            if(image.getWidth()!=64||image.getHeight()!=64)return null;
            int[] a=new int[4096];for(int i=0;i<a.length;i++)a[i]=swap(image.getPixelRGBA(i%64,i/64));DEFAULTS.put(id,a);return a;
        }catch(IOException|RuntimeException ignored){return null;}
    }
    public static PlayerSkin replace(AbstractClientPlayer player,PlayerSkin vanilla){
        Minecraft mc=Minecraft.getInstance();
        if(inspectRaw||OTHER_RENDERER||mc.level==null||player.level()!=mc.level||!RenderSystem.isOnRenderThread())return vanilla;
        // Existing explicit manual profiles have precedence (unless compatibility guard disables all).
        if(!enabled(player,mc))return vanilla;
        long now=System.nanoTime();UUID uuid=player.getUUID();
        Entry e=ACTIVE.get(uuid);
        try{
            int[] src=source(mc,vanilla.texture());
            if(src==null)return LocalSkinRuntime.replace(player,vanilla);
            String skinHash=hash(src);boolean slim=vanilla.model()==PlayerSkin.Model.SLIM;
            PresetEyes.Mode mode=preset(skinHash,slim);
            if(!setting("skin."+skinHash+".enabled",true)||mode==PresetEyes.Mode.ORIGINAL)return vanilla;
            if(mode==PresetEyes.Mode.AUTO){PlayerSkin manual=LocalSkinRuntime.replace(player,vanilla);if(!manual.texture().equals(vanilla.texture()))return manual;}
            if(e==null||e.source!=src||e.model!=vanilla.model()||!e.input.equals(vanilla.texture())){
                if(e!=null){retire(e);ACTIVE.remove(uuid);}
                String hash=hash(src);
                if(!setting("skin."+hash+".enabled",true))return vanilla;
                AutoEyes.Plan plan=plan(src,vanilla.model()==PlayerSkin.Model.SLIM,hash);
                List<SurfaceMotion.Mark> surfaces=surfaces(hash,vanilla.model()==PlayerSkin.Model.SLIM,plan);
                if(ACTIVE.size()>=MAX_ACTIVE&&player==mc.player){
                    var victim=ACTIVE.entrySet().stream().filter(en->!en.getKey().equals(uuid)).min(Comparator.comparingLong(en->en.getValue().seen)).orElse(null);
                    if(victim!=null){retire(victim.getValue());ACTIVE.remove(victim.getKey());}
                }
                if(ACTIVE.size()>=MAX_ACTIVE||(surfaces.isEmpty()&&(plan.eyes().isEmpty()||disabled(plan,hash,uuid)==(1L<<plan.eyes().size())-1)))return vanilla;
                int[] atlas=AutoEyes.upscale(src,SCALE);
                NativeImage im=new NativeImage(SIDE,SIDE,false);write(im,atlas);
                DynamicTexture t=new DynamicTexture(im);t.setFilter(false,false);
                ResourceLocation out=ResourceLocation.fromNamespaceAndPath("reme_livingskin","dynamic/auto/"+uuid+"/"+(++serial));
                mc.getTextureManager().register(out,t);
                e=new Entry(src,vanilla,plan,surfaces,t,out,atlas,uuid);ACTIVE.put(uuid,e);
                LOG.info("LivingSkin auto binding player={} skin={} plan={} regions={}",uuid,hash,plan.reason(),plan.eyes().size());
            }
            if(!setting("skin."+e.hash+".enabled",true))return vanilla;
            e.seen=now;
            long flags=disabled(e.plan,e.hash,uuid);
            if(flags==(1L<<e.plan.eyes().size())-1&&e.surfaces.isEmpty())return vanilla;
            long interval=mc.player!=null&&player!=mc.player&&player.distanceToSqr(mc.player)>24*24?50_000_000L:16_000_000L;
            if(now-e.last>=interval||flags!=e.disabled){
                double dt=e.last==0?1.0/60:Math.min(.1,(now-e.last)*1e-9);e.last=now;
                double x=Mth.clamp(Mth.wrapDegrees(player.getYHeadRot()-player.yBodyRot)/55.0,-1,1)*.6;
                double y=Mth.clamp(player.getXRot()/70.0,-1,1)*.5;
                e.gx=ContinuousEye.follow(e.gx,x,dt,.075);e.gy=ContinuousEye.follow(e.gy,y,dt,.075);
                e.dilation=ContinuousEye.follow(e.dilation,player.hurtTime>0?1.3:1,dt,.13);
                double seconds=now*1e-9;
                double gx=Math.rint(e.gx*32)/32,gy=Math.rint(e.gy*32)/32,ds=Math.rint(e.dilation*32)/32;
                boolean moved=gx!=e.prevX||gy!=e.prevY||ds!=e.prevScale||flags!=e.disabled,changed=false;
                for(int i=0;i<e.plan.eyes().size();i++){
                    AutoEyes.Eye eye=e.plan.eyes().get(i);
                    boolean off=(flags&(1L<<i))!=0;
                    double cl=off?0:player.isSleeping()?1:Math.rint(SurfaceMotion.blink(seconds,e.eyeSeeds[i])*64)/64;
                    if(moved||cl!=e.eyeClosure[i]){
                        var pose=off?new ContinuousEye.Pose(0,0,1,0):new ContinuousEye.Pose(eye.reverse()?-gx:gx,gy,ds,cl);
                        changed|=AutoEyes.paint(e.atlas,SCALE,eye,pose);e.eyeClosure[i]=cl;
                    }
                }
                for(var m:e.surfaces)changed|=SurfaceMotion.paint(e.atlas,e.source,SCALE,m,seconds,player.getDeltaMovement().horizontalDistance(),surfaceEnabled(uuid,e.hash,m)?1:0);
                if(changed){write(e.texture.getPixels(),e.atlas);e.texture.upload();if(!e.witnessed){e.witnessed=true;LOG.info("LIVING_SKIN_RUNTIME_CHANGED player={} plan={} eyes={} surfaces={}",uuid,e.plan.reason(),e.plan.eyes().size(),e.surfaces.size());}}
                e.prevX=gx;e.prevY=gy;e.prevScale=ds;e.disabled=flags;
            }
            return new PlayerSkin(e.output,vanilla.textureUrl(),vanilla.capeTexture(),vanilla.elytraTexture(),vanilla.model(),vanilla.secure());
        }catch(Exception ex){
            if(e!=null){retire(e);ACTIVE.remove(uuid);}
            LOG.warn("LivingSkin auto fallback for {}",uuid,ex);return vanilla;
        }
    }
    private static void write(NativeImage im,int[] a){for(int i=0;i<a.length;i++)im.setPixelRGBA(i%SIDE,i/SIDE,swap(a[i]));}
    private static void retire(Entry e){RETIRED.add(e.output);}
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event){
        Minecraft mc=Minecraft.getInstance();long now=System.nanoTime();config(mc,now);
        if(world!=mc.level){for(Entry e:ACTIVE.values())retire(e);ACTIVE.clear();DEFAULTS.clear();world=mc.level;}
        ACTIVE.entrySet().removeIf(en->{if(now-en.getValue().seen>10_000_000_000L){retire(en.getValue());return true;}return false;});
        for(ResourceLocation id:RETIRED)mc.getTextureManager().release(id);RETIRED.clear();
    }
}

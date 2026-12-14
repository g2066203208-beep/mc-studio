package dev.aeroprobe;

import com.google.gson.*;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** An orthographic top view of Create's actual large cogwheel. No mod textures are bundled. */
final class NativeTerritoryIcons {
    static final ResourceLocation EMERALD=ResourceLocation.withDefaultNamespace("textures/item/emerald.png");
    static final ResourceLocation CREATE_GEAR=ResourceLocation.fromNamespaceAndPath("realwalkers","runtime/native_create_large_cogwheel");
    static final ResourceLocation ANVIL=ResourceLocation.fromNamespaceAndPath("realwalkers","runtime/native_minecraft_anvil");
    private static final ResourceLocation ANVIL_MODEL=ResourceLocation.withDefaultNamespace("models/block/anvil.json");
    private static volatile Object anvilResources;
    private static boolean anvilAvailable;
    private static final ResourceLocation MODEL=ResourceLocation.fromNamespaceAndPath("create","models/block/large_cogwheel.json");
    private static boolean attempted,available;
    private NativeTerritoryIcons(){}

    static boolean gearReady(Minecraft mc){
        if(attempted)return available;
        attempted=true;
        var images=new HashMap<String,NativeImage>();
        NativeImage output=null;
        try {
            var rm=mc.getResourceManager();
            JsonObject model;
            try(var reader=new InputStreamReader(rm.getResourceOrThrow(MODEL).open(),StandardCharsets.UTF_8)){
                model=JsonParser.parseReader(reader).getAsJsonObject();
            }
            var refs=model.getAsJsonObject("textures");
            var elements=new ArrayList<JsonObject>();
            for(var v:model.getAsJsonArray("elements")) {
                var e=v.getAsJsonObject();
                if(e.getAsJsonObject("faces").has("up"))elements.add(e);
            }
            elements.sort(Comparator.comparingDouble(e->n(e.getAsJsonArray("to"),1)));
            if(elements.isEmpty())return false;
            output=new NativeImage(64,64,true);
            for(var e:elements){
                var f=e.getAsJsonObject("faces").getAsJsonObject("up");
                String ref=f.get("texture").getAsString();
                if(ref.startsWith("#"))ref=refs.get(ref.substring(1)).getAsString();
                var tex=images.get(ref);
                if(tex==null){
                    var id=ResourceLocation.parse(ref).withPath(s->"textures/"+s+".png");
                    try(var stream=rm.getResourceOrThrow(id).open()){tex=NativeImage.read(stream);}
                    images.put(ref,tex);
                }
                var low=e.getAsJsonArray("from");var hi=e.getAsJsonArray("to");
                var uv=f.getAsJsonArray("uv");
                double angle=0,ox=8,oz=8;
                if(e.has("rotation")){
                    var rot=e.getAsJsonObject("rotation");
                    if(!rot.get("axis").getAsString().equals("y"))throw new IllegalArgumentException("Unexpected Create gear face axis");
                    angle=Math.toRadians(rot.get("angle").getAsDouble());
                    ox=n(rot.getAsJsonArray("origin"),0);oz=n(rot.getAsJsonArray("origin"),2);
                }
                int rotuv=f.has("rotation")?f.get("rotation").getAsInt()/90:0;
                double cos=Math.cos(angle),sin=Math.sin(angle);
                for(int z=0;z<64;z++)for(int x=0;x<64;x++){
                    double ax=(x+.5)/64*36-10-ox, az=(z+.5)/64*36-10-oz;
                    double mx=ox+cos*ax-sin*az,mz=oz+sin*ax+cos*az;
                    double u=(mx-n(low,0))/(n(hi,0)-n(low,0)),v=(mz-n(low,2))/(n(hi,2)-n(low,2));
                    if(u<0||u>=1||v<0||v>=1)continue;
                    for(int j=0;j<rotuv;j++){double previous=u;u=v;v=1-previous;}
                    int tx=Math.min(tex.getWidth()-1,Math.max(0,(int)((n(uv,0)+(n(uv,2)-n(uv,0))*u)*tex.getWidth()/16)));
                    int tz=Math.min(tex.getHeight()-1,Math.max(0,(int)((n(uv,1)+(n(uv,3)-n(uv,1))*v)*tex.getHeight()/16)));
                    int pixel=tex.getPixelRGBA(tx,tz);
                    if((pixel>>>24)>0)output.setPixelRGBA(x,z,pixel);
                }
            }
            mc.getTextureManager().register(CREATE_GEAR,new DynamicTexture(output));
            output=null;
            available=true;
            LogUtils.getLogger().info("JJ_NATIVE_BORDER_ASSETS emerald={} gear={} (Create's actual model and {} native textures)",EMERALD,MODEL,images.size());
        }catch(Exception e){LogUtils.getLogger().warn("JJ_NATIVE_BORDER_ASSETS Create gear source unavailable; retaining old style",e);}
        finally{
            for(var tex:images.values())tex.close();
            if(output!=null)output.close();
        }
        return available;
    }
    /** West side of the active baked anvil geometry, with the original resource UVs and transparent negative space. */
    static boolean anvilReady(Minecraft mc) {
        var rm=mc.getResourceManager();
        if(anvilResources==rm)return anvilAvailable;
        anvilResources=rm;anvilAvailable=false;
        var images=new HashMap<String,NativeImage>();
        NativeImage output=null;
        try{
            var refs=new HashMap<String,String>();
            JsonObject model=readModel(rm,ANVIL_MODEL);
            JsonArray elements=null;
            for(int depth=0;depth<6;depth++){
                if(model.has("textures"))for(var e:model.getAsJsonObject("textures").entrySet())
                    refs.putIfAbsent(e.getKey(),e.getValue().getAsString());
                if(model.has("elements")){elements=model.getAsJsonArray("elements");break;}
                if(!model.has("parent"))break;
                var parent=ResourceLocation.parse(model.get("parent").getAsString()).withPath(q->"models/"+q+".json");
                model=readModel(rm,parent);
            }
            if(elements==null||elements.isEmpty())return false;
            var faces=new ArrayList<JsonObject>();
            for(var v:elements)if(v.getAsJsonObject().getAsJsonObject("faces").has("west"))faces.add(v.getAsJsonObject());
            faces.sort(Comparator.comparingDouble((JsonObject e)->n(e.getAsJsonArray("from"),0)).reversed());
            if(faces.isEmpty())return false;
            output=new NativeImage(64,64,true);
            for(var e:faces){
                var lo=e.getAsJsonArray("from");var hi=e.getAsJsonArray("to");
                var f=e.getAsJsonObject("faces").getAsJsonObject("west");var uv=f.getAsJsonArray("uv");
                String ref=f.get("texture").getAsString();
                for(int i=0;i<8 && ref.startsWith("#");i++)ref=Objects.requireNonNull(refs.get(ref.substring(1)));
                var tex=images.get(ref);
                if(tex==null){
                    try(var stream=rm.getResourceOrThrow(ResourceLocation.parse(ref).withPath(q->"textures/"+q+".png")).open()){tex=NativeImage.read(stream);}
                    images.put(ref,tex);
                }
                int turns=f.has("rotation")?Math.floorMod(f.get("rotation").getAsInt()/90,4):0;
                for(int py=0;py<64;py++)for(int px=0;px<64;px++){
                    double z=(px+.5)/64*18-1,y=17-(py+.5)/64*18;
                    double u=(z-n(lo,2))/(n(hi,2)-n(lo,2)),v=(n(hi,1)-y)/(n(hi,1)-n(lo,1));
                    if(u<0||v<0||u>=1||v>=1)continue;
                    for(int k=0;k<turns;k++){double old=u;u=v;v=1-old;}
                    int tx=Math.clamp((int)((n(uv,0)+(n(uv,2)-n(uv,0))*u)*tex.getWidth()/16),0,tex.getWidth()-1);
                    int ty=Math.clamp((int)((n(uv,1)+(n(uv,3)-n(uv,1))*v)*tex.getHeight()/16),0,tex.getHeight()-1);
                    int pixel=tex.getPixelRGBA(tx,ty);
                    if((pixel>>>24)>0)output.setPixelRGBA(px,py,pixel);
                }
            }
            mc.getTextureManager().register(ANVIL,new DynamicTexture(output));output=null;anvilAvailable=true;
            LogUtils.getLogger().info("JJ_NATIVE_DWARF_ANVIL loaded current resource-pack model and textures");
        }catch(Exception e){LogUtils.getLogger().warn("Dwarf boundary original anvil unavailable",e);}
        finally{for(var tex:images.values())tex.close();if(output!=null)output.close();}
        return anvilAvailable;
    }
    private static JsonObject readModel(net.minecraft.server.packs.resources.ResourceManager rm,ResourceLocation id) throws java.io.IOException{
        try(var reader=new InputStreamReader(rm.getResourceOrThrow(id).open(),StandardCharsets.UTF_8)){
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
    @net.neoforged.fml.common.EventBusSubscriber(modid="aeroprobe",
            value=net.neoforged.api.distmarker.Dist.CLIENT,bus=net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
    static final class Reload {
        @net.neoforged.bus.api.SubscribeEvent
        static void register(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event){
            event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) rm->anvilResources=null);
        }
    }
    private static double n(JsonArray a,int i){return a.get(i).getAsDouble();}
    static boolean isNative(ResourceLocation id){return EMERALD.equals(id)||CREATE_GEAR.equals(id)||ANVIL.equals(id);}
}

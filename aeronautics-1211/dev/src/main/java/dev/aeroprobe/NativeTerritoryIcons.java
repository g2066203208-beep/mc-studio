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
    private static double n(JsonArray a,int i){return a.get(i).getAsDouble();}
    static boolean isNative(ResourceLocation id){return EMERALD.equals(id)||CREATE_GEAR.equals(id);}
}

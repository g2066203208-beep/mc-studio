package dev.reme.livingskin;
import com.google.gson.*;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.slf4j.Logger;

/** Explicit opt-in local profile. No network, no model or RenderLayer replacement. */
public final class LocalSkinRuntime {
    private static final Logger LOG=LogUtils.getLogger();
    private static final ResourceLocation LIVE=ResourceLocation.fromNamespaceAndPath("reme_livingskin","dynamic/local");
    private static String checked="";
    private static Binding binding;
    private static final class Binding {
        final int[] source; final List<SkinCore.Region> regions; final DynamicTexture texture;
        int[] previous; long lastTick=Long.MIN_VALUE;
        Binding(int[] s,List<SkinCore.Region> r,DynamicTexture t){source=s;regions=r;texture=t;}
    }
    public static PlayerSkin replace(AbstractClientPlayer player,PlayerSkin vanilla) {
        Minecraft mc=Minecraft.getInstance();
        if(mc.player!=player || !RenderSystem.isOnRenderThread())return vanilla;
        String key=player.getUUID()+"|"+vanilla.texture()+"|"+vanilla.model();
        if(!key.equals(checked)){
            checked=key;
            if(binding!=null){mc.getTextureManager().release(LIVE);binding=null;}
            LOG.info("LivingSkin local binding: UUID={} sourceTexture={} model={}",player.getUUID(),vanilla.texture(),vanilla.model().name());
            try { binding=load(mc,player,vanilla); }
            catch(Exception e){LOG.warn("LivingSkin profile rejected; using vanilla",e);}
        }
        if(binding==null)return vanilla;
        try {
            long tick=player.level().getGameTime();
            if(tick!=binding.lastTick){
                SkinCore.Input input=new SkinCore.Input(tick,player.getUUID().hashCode(),player.getDeltaMovement().horizontalDistance(),
                    net.minecraft.util.Mth.wrapDegrees(player.getYHeadRot()-player.yBodyRot),player.getXRot(),player.hurtTime>0,player.isSleeping());
                int[] pixels=SkinCore.compose(binding.source,binding.regions,input);
                if(!Arrays.equals(pixels,binding.previous)){
                    write(binding.texture.getPixels(),pixels);binding.texture.upload();binding.previous=pixels;
                }
                binding.lastTick=tick;
            }
            return new PlayerSkin(LIVE,vanilla.textureUrl(),vanilla.capeTexture(),vanilla.elytraTexture(),vanilla.model(),vanilla.secure());
        }catch(Exception e){LOG.warn("LivingSkin render fallback",e);mc.getTextureManager().release(LIVE);binding=null;return vanilla;}
    }
    private static Binding load(Minecraft mc,AbstractClientPlayer p,PlayerSkin vanilla)throws Exception{
        Path root=mc.gameDirectory.toPath().resolve("config/reme_livingskin").resolve(p.getUUID().toString());
        Path json=root.resolve("profile.json"); if(!Files.isRegularFile(json))return null;
        if(Files.size(json)>262144)throw new IOException("profile too large");
        JsonObject j=JsonParser.parseString(Files.readString(json)).getAsJsonObject();
        if(j.get("version").getAsInt()!=1 || !j.get("sourceTexture").getAsString().equals(vanilla.texture().toString()) ||
           !j.get("model").getAsString().equalsIgnoreCase(vanilla.model().name()))throw new IOException("binding mismatch");
        byte[] raw=read(root,"skin.png");
        if(!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw)).equalsIgnoreCase(j.get("sha256").getAsString()))
            throw new IOException("source PNG hash mismatch");
        int[] source=decode(raw); List<SkinCore.Region> regions=new ArrayList<>();
        JsonArray array=j.getAsJsonArray("regions");if(array.size()>128)throw new IOException("too many regions");
        int totalFrames=0;
        for(JsonElement e:array){
            JsonObject r=e.getAsJsonObject(); int[] maskPixels=decode(read(root,r.get("mask").getAsString()));
            BitSet mask=new BitSet(4096);for(int i=0;i<4096;i++)if((maskPixels[i]>>>24)>0)mask.set(i);
            List<int[]> frames=new ArrayList<>();JsonArray fa=r.getAsJsonArray("frames");
            if(fa.size()>32 || (totalFrames+=fa.size())>256)throw new IOException("too many frames");
            for(JsonElement f:fa)frames.add(decode(read(root,f.getAsString())));
            regions.add(new SkinCore.Region(SkinCore.Driver.valueOf(r.get("driver").getAsString()),mask,List.copyOf(frames),r.get("period").getAsInt(),r.has("offset")?r.get("offset").getAsInt():0));
        }
        SkinCore.validate(source,regions,vanilla.model()==PlayerSkin.Model.SLIM);
        if(regions.isEmpty())return null;
        NativeImage nativeImage=new NativeImage(64,64,false);write(nativeImage,source);
        DynamicTexture texture=new DynamicTexture(nativeImage);
        mc.getTextureManager().register(LIVE,texture);
        return new Binding(source,List.copyOf(regions),texture);
    }
    private static byte[] read(Path root,String name)throws IOException{
        Path path=root.resolve(name).normalize();
        if(!path.startsWith(root.normalize()) || !Files.isRegularFile(path) || !path.toRealPath().startsWith(root.toRealPath()) || Files.size(path)>1048576)
            throw new IOException("invalid file: "+name);
        return Files.readAllBytes(path);
    }
    private static int[] decode(byte[] data)throws IOException{
        // Read dimensions before raster decode to prevent decompression bombs.
        try(var stream=ImageIO.createImageInputStream(new ByteArrayInputStream(data))){
            var readers=ImageIO.getImageReaders(stream);if(!readers.hasNext())throw new IOException("not an image");
            var reader=readers.next();
            try{reader.setInput(stream);if(!reader.getFormatName().equalsIgnoreCase("png")||reader.getWidth(0)!=64||reader.getHeight(0)!=64)throw new IOException("expected 64x64 PNG");
                BufferedImage im=reader.read(0);return im.getRGB(0,0,64,64,null,0,64);
            }finally{reader.dispose();}
        }
    }
    private static void write(NativeImage im,int[] argb){
        for(int i=0;i<4096;i++){int c=argb[i];int abgr=(c&0xff00ff00)|((c&0xff)<<16)|((c>>>16)&0xff);im.setPixelRGBA(i%64,i/64,abgr);}
    }
}

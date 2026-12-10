package dev.realwalkers;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
final class ProceduralWounds {
 private static final LinkedHashMap<UUID,PlayerSkin> CACHE=new LinkedHashMap<>(384,.75f,true);
 private static final Set<UUID> BROKEN=new HashSet<>();
 private static final int[][] COLOR={{0,0,0},{66,39,36},{129,54,45},{91,59,46},{190,174,140},{237,227,192}};
 private static final int LIMIT=256;
 static PlayerSkin skin(UUID id,int stage){
  if(stage!=1)return UndeadLook.skin(id,stage);
  var mc=Minecraft.getInstance(); if(!mc.isSameThread())return UndeadLook.skin(id,stage);
  var old=CACHE.get(id);if(old!=null && mc.getTextureManager().getTexture(old.texture()) instanceof DynamicTexture)return old;
  if(BROKEN.contains(id))return UndeadLook.skin(id,stage);
  boolean slim=UndeadLook.slim(id);
  String style=slim?"slim":"wide";
  var base=ResourceLocation.withDefaultNamespace("textures/entity/player/"+style+"/"+(slim?"alex":"steve")+".png");
  var key=ResourceLocation.fromNamespaceAndPath("realwalkers","generated/undead/"+id);
  try(var in=mc.getResourceManager().open(base)){
   NativeImage img=NativeImage.read(in);
   boolean transferred=false;
   try {
    if(img.getWidth()!=64||img.getHeight()!=64)throw new IllegalStateException("expected 64x64 model skin");
    for(var cut:WoundLayout.make(id,slim)){
     for(int j=0;j<cut.h();j++)for(int i=0;i<cut.w();i++){
      int v=cut.pixels()[j][i];if(v==0)continue;
      int x=cut.x()+i,y=cut.y()+j; var p=cut.p();
      int[] c=COLOR[v];int varied=((p.u()+x*3+p.v()+y*7)^id.hashCode())&7;
      img.setPixelRGBA(p.u()+x,p.v()+y,0xff000000|((c[2]+varied)<<16)|((c[1]+varied)<<8)|(c[0]+varied));
      int ox=p.ou()+x,oy=p.ov()+y;
      int cloth=img.getPixelRGBA(ox,oy);
      // The outer skin is a separate UV shell: preserve intact fabric, and leave
      // a tinted ragged thread on some edge pixels only when fabric exists there.
      if(v==2 && (varied&3)==0 && (cloth>>>24)>127){
       int rr=(cloth&255)*2/3,gg=((cloth>>>8)&255)/2,bb=((cloth>>>16)&255)/2;
       img.setPixelRGBA(ox,oy,0xff000000|(bb<<16)|(gg<<8)|rr);
      } else img.setPixelRGBA(ox,oy,0);
     }
    }
    mc.getTextureManager().register(key,new DynamicTexture(img));transferred=true;
   } finally {if(!transferred)img.close();}
   var result=new PlayerSkin(key,null,null,null,slim?PlayerSkin.Model.SLIM:PlayerSkin.Model.WIDE,true);
   CACHE.put(id,result);
   while(CACHE.size()>LIMIT){var iter=CACHE.entrySet().iterator();var entry=iter.next();mc.getTextureManager().release(entry.getValue().texture());iter.remove();}
   return result;
  }catch(Exception e){if(BROKEN.size()<LIMIT)BROKEN.add(id);return UndeadLook.skin(id,stage);}
 }
}

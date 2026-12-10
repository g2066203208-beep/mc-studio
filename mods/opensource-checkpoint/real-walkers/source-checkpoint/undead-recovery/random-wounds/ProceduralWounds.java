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
 private static final int[][] COLOR={{0,0,0},{75,46,44},{124,66,55},{102,80,66},{199,186,148},{233,221,178}};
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
      img.setPixelRGBA(p.ou()+x,p.ov()+y,0);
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

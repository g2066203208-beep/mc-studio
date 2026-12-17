package dev.realwalkers;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class WantedNoticeClient {
 static final ResourceLocation PAPER=ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/godone_wanted_notice.png");
 static final int[] INK={167,38,27,255};
 static final int SEAL_SIZE=20;
 static boolean ring(int x,int y){
  double dx=x-9.5,dy=y-9.5,d=dx*dx+dy*dy;
  return d>=65&&d<=94&&((x*19+y*13)%31!=0);
 }
 static final Map<UUID,CompletableFuture<PlayerSkin>> PROFILES=new LinkedHashMap<>(64,.75f,true){
  protected boolean removeEldestEntry(Map.Entry<UUID,CompletableFuture<PlayerSkin>> e){return size()>128;}
 };
 @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){e.registerEntityRenderer(WantedNotice.TYPE,Render::new);}
 static void capturePhoto(){
  var m=Minecraft.getInstance();
  net.minecraft.client.Screenshot.grab(m.gameDirectory,m.getMainRenderTarget(),message->{});
 }
 static void open(WantedNotice a){Minecraft.getInstance().setScreen(new Parchment(a));}
 static final class Parchment extends Screen {
  final WantedNotice poster;
  static final ResourceLocation BG=ResourceLocation.fromNamespaceAndPath("realwalkers","textures/gui/godone_notice_details.png");
  Parchment(WantedNotice w){super(Component.literal("通缉单"));poster=w;}
  @Override public boolean isPauseScreen(){return false;}
  @Override public void render(GuiGraphics g,int mx,int my,float tick){
   g.fill(0,0,width,height,0x8c17110b);float factor=Math.min(1f,Math.min((width-12)/224f,(height-12)/172f));
   g.pose().pushPose();g.pose().translate((width-224*factor)*.5f,(height-172*factor)*.5f,0);g.pose().scale(factor,factor,1);
   g.blit(BG,0,0,224,172,0f,0f,112,86,112,86);
   g.drawCenteredString(font,Component.literal("通 缉 令"),112,17,0xff6d2c22);
   var tex=portrait(poster);
   if(tex!=null){
    g.blit(tex,25,49,42,42,8f,8f,8,8,64,64);
    g.blit(tex,25,49,42,42,40f,8f,8,8,64,64);
   }
   String status=poster.demo()?"测试样张 · 不通缉":poster.active()?"已盖章 · 有效":poster.sealId()==null?"未盖章 · 无效":"已撤销 · 无效";
   line(g,"对象："+(poster.suspect().isEmpty()?"未登记":poster.suspect()),85,48);
   line(g,"签发："+(poster.city().isEmpty()?"未签发":poster.city()),85,66);
   line(g,status,85,84);
   line(g,poster.reward()>0?"赏金："+poster.reward()+" 天使币":"案由：未登记",85,102);
   if(poster.active()&&poster.flag()>0){
    g.pose().pushPose();g.pose().translate(36,122,0);g.pose().mulPose(Axis.ZP.rotationDegrees(-9));
    for(int a=0;a<SEAL_SIZE;a++)for(int b=0;b<SEAL_SIZE;b++)
     if(ring(a,b))g.fill(a-10,b-10,a-9,b-9,0xffa7261b);
    g.setColor(1,.24f,.19f,1);
    g.blit(dev.realwalkers.territory.TerritoryNativeItems.sprite(poster.flag()),-6,-6,12,12,0f,0f,16,16,16,16);
    g.setColor(1,1,1,1);g.pose().popPose();
   }
   g.drawCenteredString(font,Component.literal("交人领赏认签发国"),112,147,0xff795636);
   g.pose().popPose();
  }
  private void line(GuiGraphics g,String s,int x,int y){g.drawString(font,font.plainSubstrByWidth(s,125),x,y,0xff59351f,false);}
 }
 static ResourceLocation portrait(WantedNotice a){
  var m=Minecraft.getInstance();String s=a.skin();
  if(!a.isPlayerPoster()){
   if(!s.matches("[0-9a-f]{64}:(slim|wide)"))return null;
   var id=ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/npc_pool/"+s.substring(0,64)+".png");
   return m.getResourceManager().getResource(id).isPresent()?id:null;
  }
  var id=a.target();if(id==null)return null;
  var connection=m.getConnection();
  var info=connection==null?null:connection.getPlayerInfo(id);
  if(info!=null){var online=info.getSkin();if(online.textureUrl()!=null)return online.texture();}
  var f=PROFILES.computeIfAbsent(id,k->CompletableFuture.supplyAsync(()->{
   var profile=m.getMinecraftSessionService().fetchProfile(k,true);
   return profile==null?null:profile.profile();
  },net.minecraft.Util.backgroundExecutor()).thenCompose(profile->profile==null?CompletableFuture.completedFuture(null):m.getSkinManager().getOrLoad(profile)));
  if(!f.isDone()||f.isCompletedExceptionally()||f.isCancelled())return null;
  var actual=f.getNow(null);return actual==null||actual.textureUrl()==null?null:actual.texture();
 }
 static final class Render extends EntityRenderer<WantedNotice>{
  Render(EntityRendererProvider.Context c){super(c);}
  @Override public ResourceLocation getTextureLocation(WantedNotice n){return PAPER;}
  @Override public void render(WantedNotice n,float y,float t,PoseStack p,MultiBufferSource b,int light){
   p.pushPose();
   switch(n.getDirection()){
    case NORTH->p.mulPose(Axis.YP.rotationDegrees(180));case EAST->p.mulPose(Axis.YP.rotationDegrees(90));
    case WEST->p.mulPose(Axis.YP.rotationDegrees(-90));case UP->p.mulPose(Axis.XP.rotationDegrees(-90));
    case DOWN->p.mulPose(Axis.XP.rotationDegrees(90));default->{}
   }
   p.translate(0,0,-.020);
   quad(b.getBuffer(RenderType.entityCutoutNoCull(PAPER)),p.last(),-.40625f,-.40625f,.40625f,.40625f,0,0,1,1,light);
   var head=portrait(n);
   if(head!=null){
    p.translate(0,0,.0015);
    quad(b.getBuffer(RenderType.entityCutoutNoCull(head)),p.last(),-.203125f,-.2793f,.203125f,.127f,.125f,.125f,.25f,.25f,light);
    p.translate(0,0,.0015);
    quad(b.getBuffer(RenderType.entityCutoutNoCull(head)),p.last(),-.203125f,-.2793f,.203125f,.127f,.625f,.125f,.75f,.25f,light);
   }
   if(n.active()&&n.flag()>0){
    p.pushPose();p.translate(.276f,-.277f,.003);p.mulPose(Axis.ZP.rotationDegrees(9));
    var ink=b.getBuffer(RenderType.entityCutoutNoCull(ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png")));
    float k=.205f/SEAL_SIZE;
    for(int a=0;a<SEAL_SIZE;a++)for(int z=0;z<SEAL_SIZE;z++)if(ring(a,z))
     inkQuad(ink,p.last(),(a-10)*k,(z-10)*k,(a-9)*k,(z-9)*k,light);
    p.translate(0,0,.001);
    var seal=b.getBuffer(RenderType.entityCutoutNoCull(dev.realwalkers.territory.TerritoryNativeItems.sprite(n.flag())));
    inkQuad(seal,p.last(),-.065f,-.065f,.065f,.065f,light);p.popPose();
   }
   p.popPose();
  }
  static void inkQuad(VertexConsumer c,PoseStack.Pose p,float x,float y,float X,float Y,int l){
   inkPt(c,p,x,y,0,1,l);inkPt(c,p,X,y,1,1,l);inkPt(c,p,X,Y,1,0,l);inkPt(c,p,x,Y,0,0,l);
  }
  static void inkPt(VertexConsumer c,PoseStack.Pose p,float x,float y,float u,float v,int l){
   c.addVertex(p.pose(),x,y,0).setColor(INK[0],INK[1],INK[2],INK[3]).setUv(u,v)
    .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(l).setNormal(p,0,0,1);
  }
  static void quad(VertexConsumer c,PoseStack.Pose p,float x,float y,float X,float Y,float u,float v,float U,float V,int l){
   pt(c,p,x,y,u,V,l);pt(c,p,X,y,U,V,l);pt(c,p,X,Y,U,v,l);pt(c,p,x,Y,u,v,l);
  }
  static void pt(VertexConsumer c,PoseStack.Pose p,float x,float y,float u,float v,int l){
   c.addVertex(p.pose(),x,y,0).setColor(255,255,255,255).setUv(u,v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(l).setNormal(p,0,0,1);
  }
 }
}

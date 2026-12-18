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
 static ResourceLocation sheet(WantedNotice a){
  return a.leaflet().isEmpty()?PAPER:ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/godone_"+a.leaflet()+".png");
 }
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
  static final int WIDTH=214,HEIGHT=229,INK_DARK=0xff322721,INK_SOFT=0xff574738,LINE=0xff8c7457;
  static final ResourceLocation BG=ResourceLocation.fromNamespaceAndPath("realwalkers","textures/gui/godone_notice_details.png");
  static final ResourceLocation WAX=ResourceLocation.fromNamespaceAndPath("realwalkers","textures/gui/godone_contract_wax.png");
  static final Map<Integer,ResourceLocation> EMBOSSED=new HashMap<>();
  final net.minecraft.world.item.ItemStack anonymousPhoto;
  Parchment(WantedNotice w){super(Component.literal(w.anonymous()?"匿名目击单":"通缉单"));poster=w;
   anonymousPhoto=w.anonymous()?WantedPhotoScreen.ExposurePreview.rawPrint(w.sourceExposure()):net.minecraft.world.item.ItemStack.EMPTY;
  }
  @Override public boolean isPauseScreen(){return false;}
  @Override public void render(GuiGraphics g,int mx,int my,float tick){
   g.fill(0,0,width,height,0x9a191612);
   float factor=Math.min(1f,Math.min((width-6f)/WIDTH,(height-6f)/HEIGHT));
   g.pose().pushPose();g.pose().translate((width-WIDTH*factor)*.5f,(height-HEIGHT*factor)*.5f,0);g.pose().scale(factor,factor,1);
   g.blit(BG,0,0,0,0,WIDTH,HEIGHT,WIDTH,HEIGHT);
   if(!poster.leaflet().isEmpty()){
    centered(g,poster.leaflet().equals("advert")?"街坊小广告":"民间告示",WIDTH/2,38,INK_DARK,1.4f);
    g.hLine(26,188,59,LINE);
    centered(g,font.plainSubstrByWidth(poster.leafletTitle().isEmpty()?"没有署名的贴纸":poster.leafletTitle(),176),
        WIDTH/2,86,INK_DARK,1f);
    centered(g,"非官方文书 · 不带通缉效力",WIDTH/2,190,INK_SOFT,.9f);
    g.pose().popPose();return;
   }
   if(poster.anonymous()){
    centered(g,"现场影像记录",WIDTH/2,27,INK_SOFT,.85f);
    centered(g,"断角会".equals(poster.organization())?"断角会悬赏令":"匿 名 目 击 单",WIDTH/2,40,INK_DARK,1.28f);
    g.hLine(27,184,57,LINE);
    g.fill(62,65,151,154,0xff8e7658);
    if(anonymousPhoto.isEmpty()||!WantedPhotoScreen.ExposurePreview.render(g,anonymousPhoto,64,67,85))
     centered(g,"原照片尚未加载",WIDTH/2,103,INK_DARK,.86f);
    String state=switch(poster.faceView()){
     case "HELMET"->"戴头盔，身份不明";case "BACK"->"背对镜头，身份不明";case "SIDE"->"侧脸，身份不明";
     case "DISTANCE"->"距离过远，身份不明";default->"脸部未拍清，身份不明";
    };
    centered(g,state,WIDTH/2,162,INK_DARK,1.06f);
    centered(g,"姓名／身份／人数／行踪：？",WIDTH/2,180,INK_SOFT,.92f);
    centered(g,"仅供查证 · 不能盖章通缉",WIDTH/2,196,INK_SOFT,.89f);
    g.pose().popPose();return;
   }
   centered(g,"国境悬赏契约",WIDTH/2,27,INK_SOFT,.85f);
   centered(g,"通 缉 令",WIDTH/2,40,INK_DARK,1.58f);
   g.hLine(27,184,57,LINE);g.hLine(44,167,59,0x7f8c7457);
   var tex=portrait(poster);
   g.fill(26,75,78,127,0xff9e8864);
   g.fill(27,76,77,126,0xffc9b591);
   if(tex!=null){
    g.blit(tex,30,79,44,44,8f,8f,8,8,64,64);
    g.blit(tex,30,79,44,44,40f,8f,8,8,64,64);
   }else line(g,"无肖像",34,97,37,INK_SOFT);
   centered(g,"目 击 肖 像",52,132,INK_SOFT,.76f);
   line(g,"通缉对象",91,74,96,INK_SOFT);
   line(g,poster.suspect().isEmpty()?"未登记":poster.suspect(),91,87,94,INK_DARK);
   g.hLine(91,185,101,LINE);
   line(g,"签发领地",91,107,96,INK_SOFT);
   line(g,poster.city().isEmpty()?"未签发":poster.city(),91,120,95,INK_DARK);
   g.hLine(27,185,147,LINE);
   line(g,poster.reward()>0?"悬赏  "+poster.reward()+" 天使币":"悬赏  未登记",27,158,135,INK_DARK);
   line(g,poster.demo()?"样张 · 不通缉":poster.active()?"已盖章 · 有效":poster.sealId()==null?"未盖章 · 无效":"已撤销 · 无效",27,173,130,INK_SOFT);
   line(g,"交人领赏认签发领地",27,188,130,INK_SOFT);
   if(poster.active()&&poster.flag()>0){
    g.pose().pushPose();g.pose().translate(165,181,0);g.pose().mulPose(Axis.ZP.rotationDegrees(-11));
    g.blit(WAX,-19,-19,0,0,37,37,37,37);
    var crest=EMBOSSED.computeIfAbsent(poster.flag(),Parchment::castCrest);
    if(crest!=null)g.blit(crest,-8,-8,0,0,16,16,16,16);
    g.pose().popPose();
   }
   g.pose().popPose();
  }
  private static ResourceLocation castCrest(int flag){
   var m=Minecraft.getInstance();
   var src=dev.realwalkers.territory.TerritoryNativeItems.sprite(flag);
   try(var stream=m.getResourceManager().open(src);
       var texture=com.mojang.blaze3d.platform.NativeImage.read(stream)){
    var ink=new com.mojang.blaze3d.platform.NativeImage(16,16,false);
    for(int y=0;y<16;y++)for(int x=0;x<16;x++){
     int pixel=texture.getPixelRGBA(x*texture.getWidth()/16,y*texture.getHeight()/16);
     int alpha=pixel>>>24,r=pixel&255,gg=(pixel>>>8)&255,b=(pixel>>>16)&255;
     int relief=130+(r*3+gg*6+b)/27;
     ink.setPixelRGBA(x,y,(alpha<<24)|((relief*37/100)<<16)|((relief*43/100)<<8)|relief);
    }
    return m.getTextureManager().register("godone_warrant_crest_"+flag,new net.minecraft.client.renderer.texture.DynamicTexture(ink));
   } catch(java.io.IOException ex){return null;}
  }
  private void centered(GuiGraphics g,String s,int x,int y,int color,float scale){
   g.pose().pushPose();g.pose().translate(x,y,0);g.pose().scale(scale,scale,1);
   g.drawString(font,s,-font.width(s)/2,0,color,false);g.pose().popPose();
  }
  private void line(GuiGraphics g,String s,int x,int y,int max,int color){g.drawString(font,font.plainSubstrByWidth(s,max),x,y,color,false);}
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
  @Override public ResourceLocation getTextureLocation(WantedNotice n){return sheet(n);}
  @Override public void render(WantedNotice n,float y,float t,PoseStack p,MultiBufferSource b,int light){
   p.pushPose();
   switch(n.getDirection()){
    case NORTH->p.mulPose(Axis.YP.rotationDegrees(180));case EAST->p.mulPose(Axis.YP.rotationDegrees(90));
    case WEST->p.mulPose(Axis.YP.rotationDegrees(-90));case UP->p.mulPose(Axis.XP.rotationDegrees(-90));
    case DOWN->p.mulPose(Axis.XP.rotationDegrees(90));default->{}
   }
   p.translate(0,0,-.020);
   quad(b.getBuffer(RenderType.entityCutoutNoCull(sheet(n))),p.last(),-.40625f,-.40625f,.40625f,.40625f,0,0,1,1,light);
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

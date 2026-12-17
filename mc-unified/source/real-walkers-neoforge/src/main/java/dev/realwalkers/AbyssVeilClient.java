package dev.realwalkers;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class AbyssVeilClient {
 private static int stage=0;
 private static long start;
 private static Hum hum;
 private static CameraType viewBeforeFall;
 private static long airStart;
 private static final int LEFT=15;
 private static final long CREDIT_DURATION=5450;
 private static final String[] CREDITS={"GODONE","黑暗世界","原世界的声息已熄灭","穿过黑泥，往下坠落"};
 private static final String[] LETTERS={
  "01110 10001 10000 10111 10001 10001 01110",
  "01110 10001 10001 10001 10001 10001 01110",
  "11110 10001 10001 10001 10001 10001 11110",
  "10001 11001 11001 10101 10011 10011 10001",
  "11111 10000 10000 11110 10000 10000 11111"
 };
 static void receive(int next){
  if(next==AbyssVeilPacket.LAND){finishCamera();return;}
  if(next<1||next>8||next==AbyssVeilPacket.TITLE&&mixActive())return;
  if(next==AbyssVeilPacket.REVEAL||next==AbyssVeilPacket.FALL_AGAIN)startCamera();
  if(next==AbyssVeilPacket.FALL_AGAIN)next=AbyssVeilPacket.CANCEL;
  if(hum!=null){Minecraft.getInstance().getSoundManager().stop(hum);hum=null;}
  stage=next==AbyssVeilPacket.CANCEL?0:next;start=Util.getMillis();
  if(stage==AbyssVeilPacket.OPEN){
   hum=new Hum();Minecraft.getInstance().getSoundManager().play(hum);
  }
 }
 private static void startCamera(){
  var mc=Minecraft.getInstance();
  if(viewBeforeFall==null)viewBeforeFall=mc.options.getCameraType();
  airStart=Util.getMillis();mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
  if(mc.player!=null&&mc.player.getXRot()<27)mc.player.setXRot(27);
 }
 private static void finishCamera(){
  var options=Minecraft.getInstance().options;
  if(viewBeforeFall!=null&&options.getCameraType()==CameraType.THIRD_PERSON_BACK)options.setCameraType(viewBeforeFall);
  viewBeforeFall=null;airStart=0;
 }
 public static float fallPose(LivingEntity actor){
  return viewBeforeFall!=null&&actor==Minecraft.getInstance().player&&!actor.onGround()
      ?ease(clamp((Util.getMillis()-airStart)/460d)):0;
 }
 public static boolean mixActive(){return stage>=AbyssVeilPacket.OPEN&&stage<=AbyssVeilPacket.RETURN;}
 private static float clamp(double v){return (float)Math.clamp(v,0,1);}
 private static float ease(float v){return v*v*(3-2*v);}
 public static float gain(SoundInstance sound){
  if(!mixActive()||sound==hum)return 1;
  if(stage!=AbyssVeilPacket.OPEN)return 0;
  return 1-ease(clamp((Util.getMillis()-start)/2800.0));
 }
 private static final class Hum extends AbstractTickableSoundInstance{
  Hum(){
   super(SoundEvents.BEACON_AMBIENT,SoundSource.AMBIENT,SoundInstance.createUnseededRandom());
   relative=true;looping=true;attenuation=Attenuation.NONE;volume=.08f;pitch=.62f;
  }
  @Override public void tick(){
   if(stage!=AbyssVeilPacket.OPEN){stop();return;}
   float p=clamp((Util.getMillis()-start)/3050d);
   volume=.30f*(float)Math.sin(p*Math.PI)*(1-.30f*p);
   pitch=.68f-.26f*p;
  }
 }
 @SubscribeEvent static void tick(ClientTickEvent.Post e){
  var mc=Minecraft.getInstance();
  if(viewBeforeFall!=null&&(mc.getConnection()==null||mc.level==null||mc.level.dimension()!=GodoneAbyss.REALM||mc.player!=null&&mc.player.onGround()&&Util.getMillis()-airStart>1100))finishCamera();
  if(stage==0)return;
  long ms=Util.getMillis()-start;
  if(mc.getConnection()==null||ms>18000||stage>=AbyssVeilPacket.REVEAL&&ms>7800)receive(AbyssVeilPacket.CANCEL);
 }
 public static void renderFinal(){
  if(stage==0)return;
  var mc=Minecraft.getInstance();
  var g=new GuiGraphics(mc,mc.renderBuffers().bufferSource());
  g.pose().pushPose();g.pose().translate(0,0,5000);
  paint(g);
  g.pose().popPose();g.flush();
 }
 // Preserve the native screen's tick and readiness logic; never render its vanilla text or texture on this entry.
 @SubscribeEvent(priority=EventPriority.HIGHEST) static void screen(ScreenEvent.Render.Pre e){
  if(!mixActive()||!(e.getScreen() instanceof ReceivingLevelScreen))return;
  e.setCanceled(true);
 }
 private static boolean eyeInsideMud(net.minecraft.client.Camera camera){
  var level=Minecraft.getInstance().level;
  var mud=GodoneAbyss.mudBlock();
  return level!=null&&mud!=null&&level.getBlockState(net.minecraft.core.BlockPos.containing(camera.getPosition())).is(mud);
 }
 @SubscribeEvent(priority=EventPriority.LOWEST) static void mudColor(ViewportEvent.ComputeFogColor e){
  if(!eyeInsideMud(e.getCamera()))return;
  e.setRed(0.0f);e.setGreen(0.0f);e.setBlue(0.0f);
 }
 @SubscribeEvent(priority=EventPriority.LOWEST) static void mudVision(ViewportEvent.RenderFog e){
  if(!eyeInsideMud(e.getCamera()))return;
  e.setNearPlaneDistance(-.07f);e.setFarPlaneDistance(.035f);
  e.setFogShape(com.mojang.blaze3d.shaders.FogShape.SPHERE);
  e.setCanceled(true);
 }
 private static void paint(GuiGraphics g){
  if(stage==0)return;
  long ms=Util.getMillis()-start;
  int w=g.guiWidth(),h=g.guiHeight();
  if(mixActive()){
   if(stage==AbyssVeilPacket.FIRST){
    int y=h*5/6-(int)((h*3/4+72)*clamp(ms/(double)CREDIT_DURATION));
    int alpha=(int)(255*ease(clamp(ms/550d))*(1-ease(clamp((ms-4860)/680d))));
    if(alpha>=8){
     var f=Minecraft.getInstance().font;
     for(int i=0;i<CREDITS.length;i++)
      g.drawString(f,Component.literal(CREDITS[i]),LEFT,y+i*18,(alpha<<24)|(i==0?0xe8c171:0xd5cfdf),true);
    }
   }
   return;
  }
  if(stage==AbyssVeilPacket.REVEAL||stage==AbyssVeilPacket.TITLE)logo(g,ms);
 }
 private static void logo(GuiGraphics g,long ms){
  int y=g.guiHeight()*42/100+(int)(12*(1-ease(clamp(ms/460d)))), scale=g.guiWidth()<350?2:3;
  int x=LEFT;
  int alpha=(int)(255*ease(clamp((ms-120)/550d))*(1-ease(clamp((ms-6600)/1050d))));
  if(alpha<8)return;
  float in=ease(clamp((ms-120)/600d)), out=ease(clamp((ms-6500)/1150d));
  int ox=x+6*scale;
  glyph(g,0,x,y,scale,0xf0e9db,alpha,in,out,ms);
  glyph(g,1,ox,y,scale,0xe4aa38,alpha,in,out,ms);
  glyph(g,2,x+12*scale,y,scale,0xf0e9db,alpha,in,out,ms);
  float down=ease(clamp((ms-1500)/650d));
  if(down>0){
   glyph(g,3,ox,y+8*scale,scale,0xf0e9db,alpha,down,out,ms);
   glyph(g,4,ox,y+16*scale,scale,0xf0e9db,alpha,down,out,ms);
  }
 }
 private static void glyph(GuiGraphics g,int which,int x,int y,int s,int rgb,int alpha,float in,float out,long ms){
  var key=LETTERS[which];
  for(int row=0;row<7;row++)for(int col=0;col<5;col++){
   if(key.charAt(row*6+col)!='1')continue;
   int hash=Math.floorMod(19*row+51*col+73*which,101);
   if(in<hash*.009f||out>1-hash*.009f)continue;
   int px=x+col*s,py=y+row*s;
   // Fixed, hand-shaded pixels. Neither the mark nor its texture rotates.
   boolean gold=which==1,lit=row+col<5;
   int c=alpha<<24|(gold?(lit?0xffd676:(row>4?0xb87b28:rgb)):rgb);
   g.fill(px+1,py+1,px+s+1,py+s+1,alpha<<24|0x241a19);
   g.fill(px,py,px+s,py+s,c);
   if(out>0&&hash%6==0){
    int drift=1+(int)(out*6),spark=(int)(alpha*(1-out)*.68);
    if(spark>0)g.fill(px+drift,py-drift,px+drift+1,py-drift+1,spark<<24|(gold?0xffce65:0xafa4a0));
   }
  }
 }
}

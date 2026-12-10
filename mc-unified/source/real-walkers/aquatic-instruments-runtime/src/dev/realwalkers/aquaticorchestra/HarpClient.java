package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.realwalkers.aquaticorchestra.piano.PianoFish;
import java.util.ArrayDeque;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;
import static dev.realwalkers.aquaticorchestra.HarpStrings.*;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class HarpClient {
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.harpTrace");
    private static final int[] GUIDE={0,1,2,3,4,5,6,7,6,4,2,0};
    private static final ArrayDeque<SimpleSoundInstance> voices=new ArrayDeque<>();
    private static final int[] previous={-1,-1};
    private static final boolean[] held=new boolean[2];
    private static final long[] flash=new long[8];
    private static boolean active,free;
    private static Object level,stack;
    private static int band,goal;
    private static float yaw;
    private static ResourceLocation id(String p){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,p);}
    private static ResourceLocation sample(int midi,boolean soft){return id("harp.pluck."+midi+(soft?".soft":".strong"));}
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(m.level==null||m.player==null||m.screen!=null||m.player.isSpectator())return;
        int button=e.getButton(),action=e.getAction();
        if(active&&m.level==level&&stack==m.player.getMainHandItem()){
            if(button<=2)e.setCanceled(true);
            if(button==2&&action==GLFW.GLFW_PRESS){close(m);return;}
            if(button<0||button>1)return;
            if(action==GLFW.GLFW_RELEASE){previous[button]=-1;held[button]=false;}
            if(action==GLFW.GLFW_PRESS){
                if(button==1&&Screen.hasShiftDown()){close(m);return;}
                held[button]=true;
                previous[button]=aim(m,1,-1);
                play(m,previous[button],button);
            }
        }else if(button==1&&action==GLFW.GLFW_PRESS&&
           id("harp").equals(BuiltInRegistries.ITEM.getKey(m.player.getMainHandItem().getItem()))&&
           m.hitResult!=null&&m.hitResult.getType()==HitResult.Type.MISS){
            e.setCanceled(true);
            for(var page:NOTES)for(int midi:page)
                if(m.getSoundManager().getSoundEvent(sample(midi,false))==null
                   ||(soft(midi)&&m.getSoundManager().getSoundEvent(sample(midi,true))==null)){
                    m.player.displayClientMessage(Component.literal("竖琴单弦实录未装齐"),true);return;
                }
            active=true;free=Screen.hasShiftDown();band=1;goal=0;yaw=m.player.getYRot();
            stack=m.player.getMainHandItem();level=m.level;
            resetHands();Arrays.fill(flash,Long.MIN_VALUE/2);
            if(TRACE)System.out.println("AQUA_HARP open free="+free);
        }
    }
    private static int aim(Minecraft m,float dt,int old){
        var eye=m.player.getEyePosition(dt);var body=m.player.getPosition(dt);var v=m.player.getViewVector(dt);
        double a=Math.toRadians(yaw),c=Math.cos(a),s=Math.sin(a),ex=eye.x-body.x,ez=eye.z-body.z;
        return ray(band,c*ex+s*ez,eye.y-body.y,-s*ex+c*ez,c*v.x+s*v.z,v.y,-s*v.x+c*v.z,old);
    }
    private static void play(Minecraft m,int string,int button){
        if(string<0){if(TRACE)System.out.println("AQUA_HARP silent miss");return;}
        int midi=NOTES[band][string];
        boolean recordedSoft=button==0&&soft(midi);
        long now=m.level.getGameTime();flash[string]=now;
        var pos=m.player.position();double a=Math.toRadians(yaw),c=Math.cos(a),s=Math.sin(a),x=x(band,string);
        var voice=new SimpleSoundInstance(SoundEvent.createVariableRangeEvent(sample(midi,recordedSoft)),SoundSource.PLAYERS,
            button==0?(recordedSoft?.78f:.44f):.89f,1f,RandomSource.create(),
            pos.x+c*x-s*Z,pos.y+1.43,pos.z+s*x+c*Z);
        if(voices.size()>=24)m.getSoundManager().stop(voices.removeFirst());
        voices.addLast(voice);m.getSoundManager().play(voice);
        if(!free&&band==1&&goal<GUIDE.length&&string==GUIDE[goal])goal++;
        if(TRACE)System.out.println("AQUA_HARP pluck band="+band+" string="+string+" midi="+midi+
                    " take="+(recordedSoft?"soft":"strong")+" hand="+button+" goal="+goal);
    }
    private static void resetHands(){Arrays.fill(previous,-1);Arrays.fill(held,false);}
    private static void silence(Minecraft m){while(!voices.isEmpty())m.getSoundManager().stop(voices.removeFirst());resetHands();}
    private static void close(Minecraft m){silence(m);active=false;stack=null;level=null;if(TRACE)System.out.println("AQUA_HARP close");}
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e){
        var m=Minecraft.getInstance();
        if(!active||m.level!=level||m.player==null||stack!=m.player.getMainHandItem()||m.screen!=null||e.getScrollDeltaY()==0)return;
        e.setCanceled(true);
        int next=Math.max(0,Math.min(2,band+(e.getScrollDeltaY()>0?1:-1)));
        if(next!=band){band=next;resetHands();Arrays.fill(flash,Long.MIN_VALUE/2);if(TRACE)System.out.println("AQUA_HARP band="+band);}
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!active)return;
        var m=Minecraft.getInstance();
        if(m.player==null||m.level!=level||stack!=m.player.getMainHandItem()||!m.player.isAlive()||m.player.isSpectator()){
            close(m);return;
        }
        if(m.screen!=null||!m.isWindowActive()){silence(m);return;}
        for(int h=0;h<2;h++){
            if(!held[h])continue;
            int now=aim(m,1,previous[h]),button=h;
            cross(previous[h],now,i->play(m,i,button));
            previous[h]=now;
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(!active||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var m=Minecraft.getInstance();
        if(m.level!=level||m.player==null)return;
        float dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var body=m.player.getPosition(dt);var eye=e.getCamera().getPosition();
        var p=new PoseStack();p.translate(body.x-eye.x,body.y-eye.y,body.z-eye.z);p.mulPose(Axis.YP.rotationDegrees(-yaw));
        var bs=m.renderBuffers().bufferSource();
        p.pushPose();p.translate(1.21,1.16,Z+.17);p.mulPose(Axis.YP.rotationDegrees(21));
        p.scale(1.0f,1.46f,1.02f);
        m.getItemRenderer().renderStatic(m.player.getMainHandItem(),ItemDisplayContext.NONE,0x00e000e0,OverlayTexture.NO_OVERLAY,p,bs,m.level,0);
        p.popPose();bs.endBatch();
        var v=bs.getBuffer(RenderType.debugQuads());
        long tick=m.level.getGameTime();
        int hovered=aim(m,dt,-1),target=free||band!=1||goal>=GUIDE.length?-1:GUIDE[goal];
        for(int i=0;i<NOTES[band].length;i++){
            double x=x(band,i),a=top(i),age=tick-flash[i];
            int midi=NOTES[band][i];
            int c=age<6?0xffe7a0:i==hovered?0xcaffef:i==target?0xfcc98d:midi%12==0?0xd78284:midi%12==5?0x8eaee3:0x72c2ae;
            double bend=age<7?.037*Math.sin((age+dt)*2.8)*Math.exp(-age*.32):0;
            for(int seg=0;seg<9;seg++){
                double y1=FLOOR+(a-FLOOR)*seg/9,y2=FLOOR+(a-FLOOR)*(seg+1)/9;
                double xx=x+bend*Math.sin((seg+.5)*Math.PI/9);
                ThereminClient.box(p,v,c,xx-.009,y1,Z,xx+.009,y2+.009,Z+.021);
            }
            for(double y:new double[]{a,FLOOR})
                ThereminClient.box(p,v,0xbd926a,x-.023,y-.035,Z-.018,x+.023,y+.035,Z+.053);
        }
        if(target>=0){
            p.pushPose();p.translate(x(band,target),top(target)+.12,Z);
            var frames=PianoFish.MESHES.get(3);
            for(var f:frames.get(Math.floorMod((int)((tick+dt)*.68),frames.size())))
                ThereminClient.box(p,v,f.color(),(f.y()-.5)*.27,f.x()*.18,f.z()*.07,(f.Y()-.5)*.27,f.X()*.18,f.Z()*.07);
            p.popPose();
        }
        bs.endBatch(RenderType.debugQuads());
        for(int i=0;i<NOTES[band].length;i++)
            label(m,p,bs,CelloBow.note(NOTES[band][i]),x(band,i),FLOOR-.075,i==hovered?0xffe7f8f0:0xffadddcd);
        label(m,p,bs,("潮汐竖琴 · "+new String[]{"低","中","高"}[band]+"音区"+
               (!free&&band==1?goal>=GUIDE.length?" · 练习完成":" · "+(goal+1)+"/"+GUIDE.length:"")),0,2.56,0xffffdfb3);
        label(m,p,bs,"点拨 · 按住横扫 · 滚轮换音区",0,FLOOR-.23,0xffbfdfd7);
        bs.endBatch();
    }
    private static void label(Minecraft m,PoseStack p,MultiBufferSource.BufferSource bs,String s,double x,double y,int c){
        p.pushPose();p.translate(x,y,Z-.025);p.scale(-.0063f,-.0063f,.0063f);
        m.font.drawInBatch(s,-m.font.width(s)/2f,-3,c,false,p.last().pose(),bs,Font.DisplayMode.NORMAL,0,15728880);p.popPose();
    }
    private HarpClient(){}
}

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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;
import static dev.realwalkers.aquaticorchestra.SamplerGrid.*;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class SamplerClient {
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.samplerTrace");
    private static final long[] flash=new long[16];
    private static final int[] FILL={0x9c645e,0x4c928e,0x78749c,0xa7754d};
    private static final ArrayDeque<SimpleSoundInstance> voices=new ArrayDeque<>();
    private static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,path);}
    private static ResourceLocation sample(int pad){return id("sampler.pad."+pad);}
    private static Object level,stack;
    private static boolean active,free;
    private static float yaw;
    private static int task;
    static int aim(Minecraft m,float dt){
        var body=m.player.getPosition(dt);var e=m.player.getEyePosition(dt);var v=m.player.getViewVector(dt);
        double a=Math.toRadians(yaw),c=Math.cos(a),s=Math.sin(a),ex=e.x-body.x,ez=e.z-body.z;
        return ray(c*ex+s*ez,e.y-body.y,-s*ex+c*ez,c*v.x+s*v.z,v.y,-s*v.x+c*v.z);
    }
    @SubscribeEvent public static void buttons(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(m.level==null||m.player==null||m.screen!=null||m.player.isSpectator())return;
        int button=e.getButton();
        if(active&&level==m.level&&stack==m.player.getMainHandItem()){
            if(button<=2)e.setCanceled(true);
            if(e.getAction()!=GLFW.GLFW_PRESS)return;
            if(button==2||(button==1&&Screen.hasShiftDown())){close(m);return;}
            if(button>=0&&button<=1)play(m,aim(m,1),button);
        }else if(button==1&&e.getAction()==GLFW.GLFW_PRESS&&
                id("sampler").equals(BuiltInRegistries.ITEM.getKey(m.player.getMainHandItem().getItem()))&&
                m.hitResult!=null&&m.hitResult.getType()==HitResult.Type.MISS){
            e.setCanceled(true);
            for(int i=0;i<16;i++)if(m.getSoundManager().getSoundEvent(sample(i))==null){
                m.player.displayClientMessage(Component.literal("采样打击垫音源未装齐"),true);return;
            }
            active=true;free=Screen.hasShiftDown();level=m.level;stack=m.player.getMainHandItem();yaw=m.player.getYRot();
            task=0;Arrays.fill(flash,Long.MIN_VALUE/2);
            if(TRACE)System.out.println("AQUA_SAMPLER open free="+free);
        }
    }
    private static void play(Minecraft m,int pad,int button){
        if(pad<0){if(TRACE)System.out.println("AQUA_SAMPLER silent miss");return;}
        flash[pad]=m.level.getGameTime();
        double a=Math.toRadians(yaw),c=Math.cos(a),s=Math.sin(a),xx=x(pad);
        var body=m.player.position();
        var voice=new SimpleSoundInstance(SoundEvent.createVariableRangeEvent(sample(pad)),SoundSource.PLAYERS,
             button==0?.63f:.88f,1f,RandomSource.create(),body.x+c*xx-s*Z,body.y+y(pad),body.z+s*xx+c*Z);
        if(voices.size()>=24)m.getSoundManager().stop(voices.removeFirst());
        voices.addLast(voice);m.getSoundManager().play(voice);
        if(!free&&task<GUIDE.length&&pad==GUIDE[task])task++;
        if(TRACE)System.out.println("AQUA_SAMPLER hit pad="+pad+" hand="+button+" cue="+task);
    }
    private static void silence(Minecraft m){while(!voices.isEmpty())m.getSoundManager().stop(voices.removeFirst());}
    private static void close(Minecraft m){silence(m);active=false;level=null;stack=null;if(TRACE)System.out.println("AQUA_SAMPLER close");}
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!active)return;
        var m=Minecraft.getInstance();
        if(m.player==null||m.level!=level||stack!=m.player.getMainHandItem()||!m.player.isAlive()||m.player.isSpectator()){
            close(m);return;
        }
        if(!m.isWindowActive()||m.screen!=null)silence(m);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(!active||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var m=Minecraft.getInstance();if(m.player==null||m.level!=level)return;
        float dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var eye=e.getCamera().getPosition();var body=m.player.getPosition(dt);
        var p=new PoseStack();p.translate(body.x-eye.x,body.y-eye.y,body.z-eye.z);p.mulPose(Axis.YP.rotationDegrees(-yaw));
        var bs=m.renderBuffers().bufferSource();var v=bs.getBuffer(RenderType.debugQuads());
        int selected=aim(m,dt),target=!free&&task<GUIDE.length?GUIDE[task]:-1;
        double front=Z+.016;
        ThereminClient.box(p,v,0x514347,-.81,CY-.81,Z+.069,.81,CY+.81,Z+.207);
        ThereminClient.box(p,v,0xb28a60,-.792,CY-.785,Z+.043,.792,CY+.785,Z+.083);
        ThereminClient.box(p,v,0x323d41,-.746,CY-.743,Z+.030,.746,CY+.743,Z+.072);
        for(int k=0;k<4;k++){
            double x=k<2?-.771:.748,y=k%2==0?CY+.752:CY-.774;
            ThereminClient.box(p,v,0xddbf8d,x,y,Z+.026,x+.026,y+.026,Z+.058);
        }
        for(int i=0;i<16;i++){
            double x=x(i),y=y(i);long age=m.level.getGameTime()-flash[i];
            int border=age<4?0xffe0a2:i==selected?0xc3fff0:i==target?0xffbc79:0x73807a;
            ThereminClient.box(p,v,border,x-FACE,y-FACE,Z-.004,x+FACE,y+FACE,Z+.037);
            double press=age<4?.016:0;
            ThereminClient.box(p,v,age<4?0xd6ad75:FILL[i/4],x-.139,y-.139,front-.029+press,x+.139,y+.139,front+.006);
            ThereminClient.box(p,v,age<4?0xffe719:0xadc9ad,x-.011,y+.093,Z-.023,x+.011,y+.116,Z-.009);
        }
        if(target>=0){
            p.pushPose();p.translate(x(target),y(target)+.063,Z-.09);
            var frames=PianoFish.MESHES.get(3);
            for(var f:frames.get(Math.floorMod((int)((m.level.getGameTime()+dt)*.69),frames.size())))
                ThereminClient.box(p,v,f.color(),(f.y()-.5)*.20,f.x()*.13,f.z()*.06,(f.Y()-.5)*.20,f.X()*.13,f.Z()*.06);
            p.popPose();
        }
        bs.endBatch(RenderType.debugQuads());
        for(int i=0;i<16;i++)label(m,p,bs,LABEL[i],x(i),y(i)-.054,0xfff2f3e5,.0049f);
        label(m,p,bs,free?"潮汐采样器 · 自由打击":target<0?"潮汐采样器 · 练习完成":"潮汐采样器 · "+(task+1)+"/"+GUIDE.length,
            0,CY+.91,0xffffe0ae,.0067f);
        label(m,p,bs,"左/右键敲击 · 中键退出",0,CY-.94,0xffb8e4d9,.0061f);
        bs.endBatch();
    }
    private static void label(Minecraft m,PoseStack p,MultiBufferSource.BufferSource b,String s,double x,double y,int c,float size){
        p.pushPose();p.translate(x,y,Z-.036);p.scale(-size,-size,size);
        m.font.drawInBatch(s,-m.font.width(s)/2f,-3,c,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,15728880);p.popPose();
    }
    private SamplerClient(){}
}

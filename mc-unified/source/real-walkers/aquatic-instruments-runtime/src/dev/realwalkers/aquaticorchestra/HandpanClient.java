package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import static dev.realwalkers.aquaticorchestra.HandpanSurface.*;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class HandpanClient {
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.handpanTrace");
    private static final ResourceLocation ITEM=id("handpan");
    private static final int[] GUIDE={0,3,5,0,6,7,8,4,2,1,0};
    private static final String[] NAME={"D4","A3","E4","F4","G4","A4","B♭4","C5","D5"};
    private static final int[] counts=new int[9];
    private static final long[] flash=new long[9];
    private static final ArrayDeque<SimpleSoundInstance> voices=new ArrayDeque<>();
    private static boolean active,free;
    private static Object level,stack;
    private static float yaw;
    private static int goal;
    private static long previousTick;
    private static int previousPad;
    private static ResourceLocation id(String p){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,p);}
    private static ResourceLocation sample(int midi,int variant){return id("handpan.hit."+midi+"."+variant);}
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(m.player==null||m.level==null||m.screen!=null||m.player.isSpectator())return;
        int button=e.getButton();
        if(active&&level==m.level){
            if(button<=2)e.setCanceled(true);
            if(e.getAction()!=GLFW.GLFW_PRESS)return;
            if(button==2){close(m);return;}
            if(button<=1)play(m,aim(m,1),button);
        }else if(button==1&&e.getAction()==GLFW.GLFW_PRESS&&
                ITEM.equals(BuiltInRegistries.ITEM.getKey(m.player.getMainHandItem().getItem()))&&
                m.hitResult!=null&&m.hitResult.getType()==HitResult.Type.MISS){
            e.setCanceled(true);
            for(int midi:NOTES)for(int i=1;i<=variations(midi);i++)if(m.getSoundManager().getSoundEvent(sample(midi,i))==null){
                m.player.displayClientMessage(Component.literal("手碟实录音源未装齐"),true);return;
            }
            active=true;free=Screen.hasShiftDown();stack=m.player.getMainHandItem();level=m.level;goal=0;
            previousTick=Long.MIN_VALUE;previousPad=-1;Arrays.fill(flash,Long.MIN_VALUE/2);Arrays.fill(counts,0);
            yaw=m.player.getYRot();
            if(TRACE)System.out.println("AQUA_HANDPAN open free="+free);
        }
    }
    private static int aim(Minecraft m,float delta){
        var eye=m.player.getEyePosition(delta);var body=m.player.getPosition(delta);var v=m.player.getViewVector(delta);
        double azi=Math.toRadians(yaw),c=Math.cos(azi),s=Math.sin(azi),ex=eye.x-body.x,ez=eye.z-body.z;
        return ray(c*ex+s*ez,eye.y-body.y,-s*ex+c*ez,c*v.x+s*v.z,v.y,-s*v.x+c*v.z);
    }
    private static void play(Minecraft m,int pad,int button){
        if(pad<0){if(TRACE)System.out.println("AQUA_HANDPAN silent miss");return;}
        long now=m.level.getGameTime();
        if(now==previousTick&&pad==previousPad)return;
        previousTick=now;previousPad=pad;flash[pad]=now;
        int midi=NOTES[pad],variant=1+Math.floorMod(counts[pad]++,variations(midi));
        var body=m.player.position();double a=Math.toRadians(yaw),c=Math.cos(a),s=Math.sin(a);
        var sound=new SimpleSoundInstance(SoundEvent.createVariableRangeEvent(sample(midi,variant)),
           SoundSource.PLAYERS,button==0?.66f:.83f,1f,RandomSource.create(),
           body.x+c*x(pad)-s*z(pad),body.y+PLANE,body.z+s*x(pad)+c*z(pad));
        if(voices.size()>=14)m.getSoundManager().stop(voices.removeFirst());
        voices.addLast(sound);m.getSoundManager().play(sound);
        if(!free&&goal<GUIDE.length&&pad==GUIDE[goal])goal++;
        if(TRACE)System.out.println("AQUA_HANDPAN strike pad="+pad+" midi="+midi+" take="+variant+" hand="+button+" goal="+goal);
    }
    private static void silence(Minecraft m){while(!voices.isEmpty())m.getSoundManager().stop(voices.removeFirst());}
    private static void close(Minecraft m){
        silence(m);active=false;stack=null;level=null;
        if(TRACE)System.out.println("AQUA_HANDPAN close");
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!active)return;
        var m=Minecraft.getInstance();
        if(m.player==null||m.level!=level||stack!=m.player.getMainHandItem()||!m.player.isAlive()||m.player.isSpectator()){close(m);return;}
        if(m.screen!=null||!m.isWindowActive())silence(m);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        var m=Minecraft.getInstance();
        if(!active||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS||m.level!=level||m.player==null)return;
        float dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var cam=e.getCamera().getPosition();var body=m.player.getPosition(dt);
        var p=new PoseStack();p.translate(body.x-cam.x,body.y-cam.y,body.z-cam.z);p.mulPose(Axis.YP.rotationDegrees(-yaw));
        var bs=m.renderBuffers().bufferSource();
        p.pushPose();p.translate(0,PLANE-.18,DISTANCE);p.scale(1.99f,1.13f,2.18f);
        m.getItemRenderer().renderStatic((net.minecraft.world.item.ItemStack)stack,ItemDisplayContext.NONE,
               0x00e000e0,OverlayTexture.NO_OVERLAY,p,bs,m.level,0);
        p.popPose();bs.endBatch();
        long tick=m.level.getGameTime();
        int selected=aim(m,dt);
        int target=free||goal>=GUIDE.length?-1:GUIDE[goal];
        var v=bs.getBuffer(RenderType.debugQuads());
        for(int i=0;i<9;i++){
            double cx=x(i),cz=z(i),r=i==0?CENTER_RADIUS:PAD_RADIUS;
            int color=tick-flash[i]<5?0xecfff2:i==selected?0x89edd8:i==target?0xffc07a:i==0?0xad8773:0x76a39f;
            ring(p,v,cx,cz,r,PLANE+.014,.015,color);
            if(tick-flash[i]<7)ring(p,v,cx,cz,r+.045+(tick-flash[i])*.008,PLANE+.023,.010,0x6fcabb);
            ThereminClient.box(p,v,color,cx-.021,PLANE-.006,cz-.023,cx+.021,PLANE+.012,cz+.023);
        }
        if(target>=0){
            p.pushPose();p.translate(x(target),PLANE+.18+Math.sin((tick+dt)*.18)*.021,z(target));p.mulPose(Axis.YP.rotationDegrees(25));
            var frames=PianoFish.MESHES.get(3);
            for(var f:frames.get(Math.floorMod((int)((tick+dt)*.68),frames.size())))
                ThereminClient.box(p,v,f.color(),(f.y()-.5)*.26,f.x()*.185,f.z()*.08,(f.Y()-.5)*.26,f.X()*.185,f.Z()*.08);
            p.popPose();
        }
        bs.endBatch(RenderType.debugQuads());
        String tip=selected>=0?NAME[selected]:free?"自由敲击":target<0?"练习完成":"跟着小鱼敲音区";
        labels(m,p,bs,tip,0,1.28,DISTANCE+.88,0xffdbf4eb);
        bs.endBatch();
    }
    private static void labels(Minecraft m,PoseStack p,MultiBufferSource.BufferSource b,String text,double x,double y,double z,int c){
        p.pushPose();p.translate(x,y,z);p.scale(-.0085f,-.0085f,.0085f);
        m.font.drawInBatch(text,-m.font.width(text)/2f,-3,c,true,p.last().pose(),b,Font.DisplayMode.NORMAL,0,15728880);
        p.popPose();
    }
    private static void ring(PoseStack p,VertexConsumer v,double x,double z,double r,double y,double width,int c){
        for(int i=0;i<24;i++){
            double a=i*Math.PI/12,b=(i+1)*Math.PI/12;
            pt(p,v,x,z,y,r,a,c);pt(p,v,x,z,y,r,b,c);pt(p,v,x,z,y,r-width,b,c);pt(p,v,x,z,y,r-width,a,c);
            pt(p,v,x,z,y,r-width,a,c);pt(p,v,x,z,y,r-width,b,c);pt(p,v,x,z,y,r,b,c);pt(p,v,x,z,y,r,a,c);
        }
    }
    private static void pt(PoseStack p,VertexConsumer v,double x,double z,double y,double r,double a,int c){
        v.addVertex(p.last(),(float)(x+r*Math.cos(a)),(float)y,(float)(z+r*Math.sin(a))).setColor(c>>>16&255,c>>>8&255,c&255,255);
    }
    private HandpanClient(){}
}

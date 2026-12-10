package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.realwalkers.aquaticorchestra.piano.PianoFish;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class ThereminClient {
    private static final ResourceLocation ITEM=id("theremin"), TONE=id("theremin.field");
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.thereminTrace");
    private static final ThereminField.Lesson PRACTICE=new ThereminField.Lesson();
    private static final double X_PITCH=-.75, X_VOLUME=.72, Z=2.79, ORBIT_Y=1.62;
    private static boolean active,free,armed;
    private static float yaw,pitch;
    private static Object level,stack;
    private static long started;
    private static double semitones,gain;
    private static FieldTone tone;
    private static ResourceLocation id(String p){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,p);}
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(m.player==null||m.level==null||m.screen!=null||m.player.isSpectator())return;
        int button=e.getButton();
        if(active&&level==m.level){
            if(button<=2)e.setCanceled(true);
            if((button==2||button==1)&&e.getAction()==GLFW.GLFW_PRESS)close(m);
        }else if(button==1&&e.getAction()==GLFW.GLFW_PRESS&&
            ITEM.equals(BuiltInRegistries.ITEM.getKey(m.player.getMainHandItem().getItem()))&&
            m.hitResult!=null&&m.hitResult.getType()==HitResult.Type.MISS){
            e.setCanceled(true);
            if(m.getSoundManager().getSoundEvent(TONE)==null){
                m.player.displayClientMessage(Component.literal("特雷门琴音源未安装"),true);return;
            }
            active=true;free=Screen.hasShiftDown();armed=false;stack=m.player.getMainHandItem();level=m.level;
            started=m.level.getGameTime();yaw=m.player.getYRot();pitch=m.player.getXRot();
            PRACTICE.reset();semitones=0;gain=ThereminField.volume(0);
            if(TRACE)System.out.println("AQUA_THEREMIN open free="+free);
        }
    }
    private static void release(Minecraft m){
        if(tone==null)return;
        m.getSoundManager().stop(tone);tone=null;
        if(TRACE)System.out.println("AQUA_THEREMIN off");
    }
    private static void close(Minecraft m){
        release(m);active=false;stack=null;level=null;
        if(TRACE)System.out.println("AQUA_THEREMIN close");
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!active)return;
        var m=Minecraft.getInstance();
        if(m.player==null||m.level!=level||stack!=m.player.getMainHandItem()||!m.player.isAlive()||m.player.isSpectator()){close(m);return;}
        if(m.screen!=null||!m.isWindowActive()){release(m);armed=false;PRACTICE.held=0;return;}
        semitones=ThereminField.semitones(Mth.wrapDegrees(m.player.getYRot()-yaw));
        gain=ThereminField.volume(m.player.getXRot()-pitch);
        boolean gate=GLFW.glfwGetMouseButton(m.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_LEFT)==GLFW.GLFW_PRESS;
        if(!armed){armed=!gate;return;}
        if(!free&&PRACTICE.tick(gate,semitones)&&TRACE)
            System.out.println("AQUA_THEREMIN catch step="+PRACTICE.step+" semitones="+semitones);
        if(!gate){release(m);return;}
        // One loop while held: no MIDI rounding, restarting or swapping audio on movement.
        if(tone==null){
            tone=new FieldTone();tone.update(gain,semitones);m.getSoundManager().play(tone);
            if(TRACE)System.out.println("AQUA_THEREMIN on hz="+(ThereminField.CENTRE_HZ*ThereminField.ratio(semitones)));
        }else if(TRACE&&m.level.getGameTime()%8==0)
            System.out.println("AQUA_THEREMIN glide hz="+(ThereminField.CENTRE_HZ*ThereminField.ratio(semitones))+" gain="+gain);
    }
    private static final class FieldTone extends AbstractTickableSoundInstance {
        FieldTone(){
            super(SoundEvent.createVariableRangeEvent(TONE),SoundSource.PLAYERS,RandomSource.create());
            relative=true;attenuation=Attenuation.NONE;looping=true;delay=0;
        }
        @Override public boolean canStartSilent(){return true;}
        void update(double gain,double semitones){volume=(float)gain;pitch=(float)ThereminField.ratio(semitones);}
        @Override public void tick(){update(gain,semitones);}
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        var m=Minecraft.getInstance();
        if(!active||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS||m.level!=level||m.player==null)return;
        var dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);var eye=e.getCamera().getPosition();var body=m.player.getPosition(dt);
        double time=m.level.getGameTime()-started+dt;
        var p=new PoseStack();p.translate(body.x-eye.x,body.y-eye.y,body.z-eye.z);p.mulPose(Axis.YP.rotationDegrees(-yaw));
        var bs=m.renderBuffers().bufferSource();var v=bs.getBuffer(RenderType.debugQuads());
        pillar(p,v,X_PITCH,0xd4c593);pillar(p,v,X_VOLUME,0xa9bdba);
        // A real horizontal X/Z orbit. Radius, not azimuth, selects the note.
        boolean goal=!free&&!PRACTICE.finished();
        double own=ThereminField.radius(semitones);
        ring(p,v,X_PITCH,ORBIT_Y,own,tone==null?0x658f9a:0x54ddeb);
        double angle=time*.085;
        if(goal){
            double target=ThereminField.radius(ThereminField.LESSON[PRACTICE.step]);
            ring(p,v,X_PITCH,ORBIT_Y+.018,target,PRACTICE.caught?0x76e9ad:0xd4ad75);
            double x=X_PITCH+target*Math.cos(angle),z=Z+target*Math.sin(angle);
            p.pushPose();p.translate(x,ORBIT_Y+.046,z);p.mulPose(Axis.YP.rotationDegrees((float)(-angle*180/Math.PI+90)));
            var frames=PianoFish.MESHES.get(3);
            for(var f:frames.get(Math.floorMod((int)(time*.62),frames.size())))
                box(p,v,f.color(),(f.y()-.5)*.33,f.x()*.24,f.z()*.08,(f.Y()-.5)*.33,f.X()*.24,f.Z()*.08);
            p.popPose();
        }
        // Near-side hand mark remains stable instead of forcing a chase around the pole.
        box(p,v,tone==null?0x9fc6cc:0x7ff5f8,X_PITCH-.041,ORBIT_Y-.022,Z-own-.041,X_PITCH+.041,ORBIT_Y+.048,Z-own+.041);
        // Decorative level on the other aerial; never participates in pitch judgement.
        box(p,v,0x62d6c2,X_VOLUME-.042,1.02,Z-.14,X_VOLUME+.042,1.03+gain*.68,Z-.10);
        bs.endBatch(RenderType.debugQuads());
        label(m,p,bs,"音量",X_VOLUME,1.98,0xffa7c8c5);label(m,p,bs,"音高",X_PITCH,1.98,0xffe0ce98);
        String hint=free?"自由演奏":PRACTICE.finished()?"练习完成 · 继续自由演奏":PRACTICE.caught?"接住了 · 松左键换下一条":"第 "+(PRACTICE.step+1)+"/3 条 · 对齐圆环后按左键";
        label(m,p,bs,hint,0,.90,0xffdee7df);label(m,p,bs,"左右调音高 · 上下调音量 · 中键退出",0,.77,0xff9bb8bf);bs.endBatch();
    }
    private static void label(Minecraft m,PoseStack p,MultiBufferSource.BufferSource b,String s,double x,double y,int color){
        p.pushPose();p.translate(x,y,Z-.045);p.scale(-.0068f,-.0068f,.0068f);
        m.font.drawInBatch(s,-m.font.width(s)/2f,-3,color,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,15728880);p.popPose();
    }
    private static void pillar(PoseStack p,VertexConsumer v,double x,int c){
        box(p,v,0x324c52,x-.11,1,Z-.10,x+.11,1.052,Z+.10);box(p,v,c,x-.019,1.05,Z-.019,x+.019,1.88,Z+.019);
    }
    private static void ring(PoseStack p,VertexConsumer v,double cx,double y,double r,int c){
        for(int i=0;i<40;i++){
            double a=i*Math.PI/20,b=(i+1)*Math.PI/20,r2=r+.011;
            quad(p,v,c,cx+r*Math.cos(a),y,Z+r*Math.sin(a),cx+r2*Math.cos(a),y,Z+r2*Math.sin(a),
                cx+r2*Math.cos(b),y,Z+r2*Math.sin(b),cx+r*Math.cos(b),y,Z+r*Math.sin(b));
            quad(p,v,c,cx+r*Math.cos(b),y,Z+r*Math.sin(b),cx+r2*Math.cos(b),y,Z+r2*Math.sin(b),
                cx+r2*Math.cos(a),y,Z+r2*Math.sin(a),cx+r*Math.cos(a),y,Z+r*Math.sin(a));
        }
    }
    private static void quad(PoseStack p,VertexConsumer v,int c,double... xyz){
        for(int i=0;i<12;i+=3)v.addVertex(p.last(),(float)xyz[i],(float)xyz[i+1],(float)xyz[i+2]).setColor(c>>>16&255,c>>>8&255,c&255,255);
    }
    private static void box(PoseStack p,VertexConsumer v,int c,double x,double y,double z,double X,double Y,double Z){
        quad(p,v,c,x,y,z,x,Y,z,X,Y,z,X,y,z);quad(p,v,c,X,y,Z,X,Y,Z,x,Y,Z,x,y,Z);
        quad(p,v,c,x,y,Z,x,Y,Z,x,Y,z,x,y,z);quad(p,v,c,X,y,z,X,Y,z,X,Y,Z,X,y,Z);
        quad(p,v,c,x,Y,z,x,Y,Z,X,Y,Z,X,Y,z);quad(p,v,c,x,y,Z,x,y,z,X,y,z,X,y,Z);
    }
    private ThereminClient(){}
}

package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.vertex.PoseStack;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class FluteClient {
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.fluteTrace");
    private static final int[] GUIDE={60,64,67,72,76,79,84,91,96};
    private static final double Z=FluteAim.R;
    private static final int[] TINT={0x6bada1,0x829bc2,0xb39bca,0xd9a992};
    private static final int[] PITCH_CLASS={0,2,4,5,7,9,11};
    private static Object level;
    private static ItemStack held;
    private static float yaw;
    private static boolean free,armed,won,breathing;
    private static int cue,focus=-2,candidate,dwell,stable;
    private static FluteAim.Spot jet=new FluteAim.Spot(0,0);
    private static Tone tone;
    private static ResourceLocation id(String s){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,s);}
    private static ResourceLocation clip(int n){return id("flute.live."+n);}
    @SubscribeEvent public static void buttons(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(m.player==null||m.level==null||m.screen!=null||m.player.isSpectator())return;
        int b=e.getButton(),a=e.getAction();
        if(level==m.level){
            if(b<=2)e.setCanceled(true);
            if(b==1&&a==GLFW.GLFW_PRESS)close(m);
            return;
        }
        if(b!=1||a!=GLFW.GLFW_PRESS||!id("flute").equals(BuiltInRegistries.ITEM.getKey(m.player.getMainHandItem().getItem()))
            ||m.hitResult==null||m.hitResult.getType()!=HitResult.Type.MISS)return;
        e.setCanceled(true);
        for(int n=FluteAim.LO;n<=FluteAim.HI;n++)
            if(m.getSoundManager().getSoundEvent(clip(n))==null){
                m.player.displayClientMessage(Component.literal("横笛实录音源未装齐"),true);return;
            }
        free=Screen.hasShiftDown();level=m.level;held=m.player.getMainHandItem();yaw=m.player.getYRot();
        focus=-2;candidate=-1;cue=0;dwell=0;stable=0;won=false;armed=false;breathing=false;
        if(TRACE)System.out.println("AQUA_FLUTE open free="+free);
    }
    private static void release(Minecraft m){
        if(tone==null)return;
        m.getSoundManager().stop(tone);
        if(TRACE)System.out.println("AQUA_FLUTE off midi="+tone.midi);
        tone=null;
    }
    private static void close(Minecraft m){
        release(m);level=null;held=null;
        if(TRACE)System.out.println("AQUA_FLUTE close");
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(level==null)return;
        var m=Minecraft.getInstance();
        if(m.player==null||m.level!=level||!m.player.isAlive()||m.player.isSpectator()
            ||!ItemStack.isSameItem(held,m.player.getMainHandItem())){close(m);return;}
        if(m.screen!=null||!m.isWindowActive()){release(m);armed=false;breathing=false;dwell=0;stable=0;return;}
        float xx=Mth.wrapDegrees(m.player.getYRot()-yaw),yy=m.player.getXRot();
        jet=FluteAim.world(xx,yy,m.player.getEyeHeight());
        int n=jet.midi();
        if(TRACE&&m.level.getGameTime()%4==0)System.out.printf(java.util.Locale.ROOT,"AQUA_FLUTE jet midi=%d yaw=%.3f pitch=%.3f%n",n,xx,yy);
        if(focus!=n){
            focus=n;
            if(TRACE)System.out.printf(java.util.Locale.ROOT,"AQUA_FLUTE aim=%d yaw=%.3f pitch=%.3f%n",n,xx,yy);
        }
        boolean on=GLFW.glfwGetMouseButton(m.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_LEFT)==GLFW.GLFW_PRESS;
        if(!armed){armed=!on;return;}
        if(!on){
            if(breathing&&won){cue++;won=false;}
            breathing=false;dwell=0;stable=0;candidate=-1;release(m);return;
        }
        breathing=true;
        if(candidate==n)stable++;else {candidate=n;stable=1;dwell=0;}
        if(stable>=2){
            if(n<0){release(m);return;}
            if(tone==null||tone.midi!=n){
                boolean slid=tone!=null;
                release(m);tone=new Tone(n);m.getSoundManager().play(tone);
                if(TRACE)System.out.printf("AQUA_FLUTE on midi=%d row=%d move=%b%n",n,FluteAim.row(n),slid);
            }
            if(!free&&cue<GUIDE.length&&!won&&n==GUIDE[cue]&&++dwell>=5){
                won=true;
                if(TRACE)System.out.printf("AQUA_FLUTE catch cue=%d midi=%d%n",cue+1,n);
            }
        }
    }
    private static final class Tone extends AbstractTickableSoundInstance {
        final int midi;
        Tone(int n){
            super(SoundEvent.createVariableRangeEvent(clip(n)),SoundSource.PLAYERS,RandomSource.create());
            midi=n;relative=true;attenuation=Attenuation.NONE;delay=0;looping=true;volume=.26f;
        }
        @Override public void tick(){
            float target=.17f+.23f*(float)(1-Mth.clamp(jet.center(midi),0,1));
            volume+=.63f*(target-volume);
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        var m=Minecraft.getInstance();
        if(level==null||level!=m.level||m.player==null||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);var pos=m.player.getPosition(dt);var cam=e.getCamera().getPosition();
        var p=new PoseStack();p.translate(pos.x-cam.x,pos.y-cam.y,pos.z-cam.z);p.mulPose(Axis.YP.rotationDegrees(-yaw));
        var bs=m.renderBuffers().bufferSource();var v=bs.getBuffer(RenderType.debugQuads());
        for(int r=0;r<4;r++){
            int lo=r==0?59:60+12*r,hi=Math.min(FluteAim.HI,71+12*r);
            double yy=FluteAim.y(lo);
            ThereminClient.box(p,v,TINT[r],FluteAim.x(hi)-.08,yy-.063,Z,FluteAim.x(lo)+.08,yy-.052,Z+.025);
        }
        int target=!free&&cue<GUIDE.length?GUIDE[cue]:-1;
        for(int n=FluteAim.LO;n<=FluteAim.HI;n++){
            double x=FluteAim.x(n),y=FluteAim.y(n);
            int color=n==focus?(breathing?0xffdc8b:0xb6efef):n==target?0xfac27f:TINT[FluteAim.row(n)];
            double w=n==focus?.058:.027, h=n==target?.040:.021;
            ThereminClient.box(p,v,color,x-w,y-h,Z-.03,x+w,y+h,Z-.006);
        }
        if(target>=0){
            p.pushPose();p.translate(FluteAim.x(target),FluteAim.y(target)+.145+Math.sin((m.level.getGameTime()+dt)*.28)*.011,Z-.02);
            var frames=PianoFish.MESHES.get(cue%PianoFish.MESHES.size());
            for(var f:frames.get(Math.floorMod((int)((m.level.getGameTime()+dt)*.62),frames.size())))
                ThereminClient.box(p,v,f.color(),(f.y()-.5)*.40,f.x()*.29,f.z()*.07,
                    (f.Y()-.5)*.40,f.X()*.29,f.Z()*.07);
            p.popPose();
        }
        // Shared player-space jet cursor. Large enough to see even with a modest FOV.
        if(Double.isFinite(jet.x())&&Math.abs(jet.x())<1.55&&jet.y()>.87&&jet.y()<2.48){
            double a=jet.x(),b=jet.y();int c=tone!=null?0xfee6a9:0x99d6d0;
            ThereminClient.box(p,v,c,a-.016,b-.016,Z-.09,a+.016,b+.084,Z-.077);
            ThereminClient.box(p,v,c,a-.052,b+.061,Z-.09,a+.052,b+.078,Z-.077);
            if(tone!=null)ThereminClient.box(p,v,c,a-.010,b-.088,Z-.094,a+.010,b-.040,Z-.078);
        }
        bs.endBatch(RenderType.debugQuads());
        for(int r=0;r<3;r++)for(int klass:PITCH_CLASS){
            int n=60+12*r+klass;
            label(m,p,bs,name(n),FluteAim.x(n),FluteAim.y(n)-.12,0xffd4e7dd,.0038f);
        }
        String status=(free?"自由演奏":cue>=GUIDE.length?"练习完成":"鱼 "+(cue+1)+"/"+GUIDE.length+" · "+name(GUIDE[cue]))
            +(focus<0?"":"    对准 "+name(focus));
        label(m,p,bs,status,0,2.61,0xffffdda1,.0066f);
        label(m,p,bs,"左右选音 · 上下换音区 · 左键吹",0,.79,0xffccecdf,.0060f);
        bs.endBatch();
    }
    private static String name(int n){return new String[]{"C","C♯","D","E♭","E","F","F♯","G","G♯","A","B♭","B"}[n%12]+(n/12-1);}
    private static void label(Minecraft m,PoseStack p,MultiBufferSource.BufferSource b,String s,double x,double y,int c,float scale){
        p.pushPose();p.translate(x,y,Z-.066);p.scale(-scale,-scale,scale);
        m.font.drawInBatch(s,-m.font.width(s)/2f,-3,c,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,15728880);p.popPose();
    }
    private FluteClient(){}
}

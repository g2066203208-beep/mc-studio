package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.realwalkers.aquaticorchestra.piano.PianoFish;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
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
public final class RecorderClient {
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.recorderTrace");
    private static final int[] GUIDE={72,74,76,77,79,81,83,84,88};
    private static final int[] TAKES=new int[128];
    private static final double Z=3.35, DX=.255, CY=1.40;
    private static Object level;
    private static ItemStack stack;
    private static float yaw;
    private static boolean free,armed,pressed,completed;
    private static int code,cue,dwell,focus,changeWait;
    private static Voice sound;
    private static ResourceLocation id(String s){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,s);}
    private static ResourceLocation note(int n,int take){return id("recorder.live."+n+"."+take);}
    private static int pointed(Minecraft m){
        double along=Z*Math.tan(Math.toRadians(Mth.wrapDegrees(m.player.getYRot()-yaw)))/DX;
        int i=(int)Math.round(along+3.5);
        return i>=0&&i<8?i:-1;
    }
    @SubscribeEvent public static void buttons(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(m.player==null||m.level==null||m.screen!=null||m.player.isSpectator())return;
        int b=e.getButton(),a=e.getAction();
        if(level==m.level){
            if(b<=2)e.setCanceled(true);
            if(a!=GLFW.GLFW_PRESS)return;
            if(b==1 && Screen.hasShiftDown()){close(m);return;}
            if(b==1){
                int h=focus;
                if(h>=0){
                    code=RecorderFingering.toggle(code,h);dwell=0;changeWait=3;
                    if(TRACE)System.out.printf("AQUA_REC hole=%d state=%d code=%d%n",h,RecorderFingering.state(code,h),code);
                }
            }else if(b==2){
                // Optional exit; no middle button is needed to play. Shift + right also exits.
                close(m);
            }
            return;
        }
        if(b!=1||a!=GLFW.GLFW_PRESS||!id("recorder").equals(BuiltInRegistries.ITEM.getKey(m.player.getMainHandItem().getItem()))
            ||m.hitResult==null||m.hitResult.getType()!=HitResult.Type.MISS)return;
        e.setCanceled(true);
        for(int n:RecorderFingering.pitches()) for(int t=0;t<2;t++)
            if(m.getSoundManager().getSoundEvent(note(n,t))==null){
                m.player.displayClientMessage(Component.literal("竖笛实录音源未装齐"),true);return;
            }
        free=Screen.hasShiftDown();level=m.level;stack=m.player.getMainHandItem();yaw=m.player.getYRot();
        code=0;cue=0;dwell=0;changeWait=0;focus=-2;armed=false;pressed=false;completed=false;
        if(TRACE)System.out.println("AQUA_REC open free="+free);
    }
    private static void release(Minecraft m){
        if(sound==null)return;
        m.getSoundManager().stop(sound);
        if(TRACE)System.out.println("AQUA_REC off midi="+sound.midi);
        sound=null;
    }
    private static void close(Minecraft m){
        release(m);stack=null;level=null;
        if(TRACE)System.out.println("AQUA_REC close");
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(level==null)return;
        var m=Minecraft.getInstance();
        if(m.player==null||m.level!=level||!m.player.isAlive()||m.player.isSpectator()||!ItemStack.isSameItem(stack,m.player.getMainHandItem())){close(m);return;}
        if(m.screen!=null||!m.isWindowActive()){release(m);armed=false;dwell=0;return;}
        int h=pointed(m);if(h!=focus){
            focus=h;
            if(TRACE)System.out.printf(java.util.Locale.ROOT,"AQUA_REC aim=%d delta=%.3f%n",h,Mth.wrapDegrees(m.player.getYRot()-yaw));
        }
        boolean gate=GLFW.glfwGetMouseButton(m.getWindow().getWindow(),0)==GLFW.GLFW_PRESS;
        if(!armed){armed=!gate;return;}
        if(!gate){
            if(pressed&&completed){cue++;completed=false;}
            pressed=false;dwell=0;release(m);return;
        }
        pressed=true;
        int n=RecorderFingering.midi(code);
        if(changeWait>0){changeWait--;return;}
        if(n<0){
            if(sound!=null)release(m);
            return;
        }
        if(sound==null||sound.midi!=n){
            boolean fingeringChange=sound!=null;
            release(m);
            int take=TAKES[n]++&1;
            sound=new Voice(n,take);m.getSoundManager().play(sound);
            if(TRACE)System.out.printf("AQUA_REC on midi=%d take=%d code=%d legato=%b%n",n,take,code,fingeringChange);
        }
        if(!free&&cue<GUIDE.length&&!completed&&n==GUIDE[cue]){
            if(++dwell>=6){
                completed=true;
                if(TRACE)System.out.printf("AQUA_REC catch cue=%d midi=%d%n",cue+1,n);
            }
        }else if(!completed)dwell=0;
    }
    private static final class Voice extends AbstractTickableSoundInstance {
        final int midi;
        Voice(int n,int take){
            super(SoundEvent.createVariableRangeEvent(note(n,take)),SoundSource.PLAYERS,RandomSource.create());
            midi=n;relative=true;attenuation=Attenuation.NONE;delay=0;looping=true;volume=.39f;
        }
        @Override public void tick(){}
    }
    private static double x(int h){return (3.5-h)*DX;}
    private static void pixelCircle(PoseStack p,com.mojang.blaze3d.vertex.VertexConsumer b,double x,double y,double z,double k,int center,int rim){
        String[] shape={"01110","12221","12221","12221","01110"};
        for(int v=0;v<5;v++)for(int u=0;u<5;u++){
            char c=shape[v].charAt(u);if(c=='0')continue;
            double xx=x+(u-2.5)*k,yy=y+(v-2.5)*k;
            ThereminClient.box(p,b,c=='1'?rim:center,xx,yy,z,xx+k,yy+k,z+.009);
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        var m=Minecraft.getInstance();
        if(level==null||level!=m.level||m.player==null||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);var cam=e.getCamera().getPosition();var body=m.player.getPosition(dt);
        var p=new PoseStack();p.translate(body.x-cam.x,body.y-cam.y,body.z-cam.z);p.mulPose(Axis.YP.rotationDegrees(-yaw));
        var bs=m.renderBuffers().bufferSource();var v=bs.getBuffer(RenderType.debugQuads());
        ThereminClient.box(p,v,0x3f6b62,-1.29,CY-.12,Z-.017,1.14,CY+.104,Z+.055);
        ThereminClient.box(p,v,0x83b4a4,-1.29,CY+.048,Z-.029,1.14,CY+.104,Z+.057);
        ThereminClient.box(p,v,0xc3ab6a,-1.13,CY-.124,Z-.03,-1.06,CY+.11,Z+.064);
        ThereminClient.box(p,v,0xdeca84,1.03,CY-.115,Z-.029,1.105,CY+.113,Z+.061);
        ThereminClient.box(p,v,0x6d8d75,1.115,CY-.07,Z-.010,1.31,CY+.075,Z+.05);
        var target=!free&&cue<GUIDE.length?RecorderFingering.ofNote(GUIDE[cue]):-1;
        for(int i=0;i<8;i++){
            int state=RecorderFingering.state(code,i);
            int ideal=target<0?-1:RecorderFingering.state(target,i);
            int rim=i==focus?0xffe7a4:ideal<0?0x94b9a3:ideal!=state?0xef9776:0x9bc6a1;
            int ink=state==0?0x233e3e:state==1?0xe8cd7a:0xaecdf2;
            pixelCircle(p,v,x(i),CY,Z-.045,.026,ink,rim);
            if(ideal!=state&&ideal>=0)ThereminClient.box(p,v,rim,x(i)-.024,CY+.115,Z-.06,x(i)+.024,CY+.158,Z-.05);
        }
        if(target>=0){
            p.pushPose();p.translate(-.14+Math.sin((m.level.getGameTime()+dt)*.09)*.075,CY+.39,Z);
            var frames=PianoFish.MESHES.get(cue%7);
            for(var f:frames.get(Math.floorMod((int)((m.level.getGameTime()+dt)*.65),frames.size())))
                ThereminClient.box(p,v,(int)f.color(),(f.y()-.5)*.50,f.x()*.38,f.z()*.12,(f.Y()-.5)*.50,f.X()*.38,f.Z()*.12);
            p.popPose();
        }
        bs.endBatch(RenderType.debugQuads());
        for(int i=0;i<8;i++)label(m,p,bs,i==0?"拇":""+i,x(i),CY-.17,i==focus?0xffffe0a4:0xffade0cc);
        label(m,p,bs,free?"自由演奏":cue>=GUIDE.length?"练习完成":"鱼 "+(cue+1)+"/"+GUIDE.length+" · "+name(GUIDE[cue]),0,CY+.675,0xffffdfa4);
        label(m,p,bs,"右键开合孔 · 左键吹 · 橙点是待改孔",0,CY-.35,0xffc3e9de);
        if(sound!=null)label(m,p,bs,name(sound.midi),0,CY+.26,0xffc3e9de);
        bs.endBatch();
    }
    private static String name(int n){return new String[]{"C","C♯","D","E♭","E","F","F♯","G","G♯","A","B♭","B"}[n%12]+(n/12-1);}
    private static void label(Minecraft m,PoseStack p,net.minecraft.client.renderer.MultiBufferSource.BufferSource b,String s,double x,double y,int c){
        p.pushPose();p.translate(x,y,Z-.064);p.scale(-.0058f,-.0058f,.0058f);
        m.font.drawInBatch(s,-m.font.width(s)/2f,-3,c,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,15728880);p.popPose();
    }
    private RecorderClient(){}
}

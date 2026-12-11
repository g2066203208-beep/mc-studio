package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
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

/** A rotary-valve and harmonic-band exercise: every sound is produced by the player's breath input. */
@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class HornClient {
    private static final ResourceLocation ITEM=id("horn");
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.hornTrace");
    private static final String[] NOTES={"C","C♯","D","E♭","E","F","F♯","G","A♭","A","B♭","B"};
    private static HornEchoInput input;
    private static net.minecraft.client.multiplayer.ClientLevel level;
    private static net.minecraft.world.item.ItemStack stack;
    private static Note tone;
    private static int band,valves,countdown;
    private static final HornEchoHeading HEADING=new HornEchoHeading();
    private static boolean paused, traceReleasePending;
    private static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,path);}

    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre e){
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null||mc.screen!=null||mc.player.isSpectator())return;
        int button=e.getButton();
        if(input!=null&&level==mc.level){
            if(button<=2)e.setCanceled(true);
            if(button==GLFW.GLFW_MOUSE_BUTTON_RIGHT&&e.getAction()==GLFW.GLFW_PRESS)close();
            return;
        }
        if(button!=GLFW.GLFW_MOUSE_BUTTON_RIGHT||e.getAction()!=GLFW.GLFW_PRESS||
           !ITEM.equals(BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()))||
           mc.hitResult==null||mc.hitResult.getType()!=HitResult.Type.MISS)return;
        e.setCanceled(true);
        int unavailable=HornEchoAssets.firstUnavailable(midi->{
            var event=mc.getSoundManager().getSoundEvent(id("hornnote.ff."+midi));
            return event!=null && event.getWeight()>0
                && mc.getResourceManager().getResource(id("sounds/notes/horn/direct/"+midi+".ogg")).isPresent();
        });
        if(unavailable>=0){
            mc.player.displayClientMessage(Component.literal("圆号缺少 "+name(unavailable)+" 的实录音源，无法开始吹奏"),true);
            if(TRACE)System.out.println("AQUA_HORN open-refused missing-midi="+unavailable);
            return;
        }
        level=mc.level;stack=mc.player.getMainHandItem();band=2;valves=0;HEADING.reset(mc.player.getYRot());
        boolean practice=!Screen.hasShiftDown();
        countdown=practice?40:0;
        input=new HornEchoInput(new HornEchoInput.Voice(){
            public void start(String event){
                tone=new Note(event);tone.follow();mc.getSoundManager().play(tone);
                if(TRACE)System.out.println("AQUA_HORN start "+event);
            }
            public void stop(){
                if(tone!=null){mc.getSoundManager().stop(tone);tone=null;}
                if(TRACE)System.out.println("AQUA_HORN stop");
            }
        },practice,breath(mc));
        if(TRACE)System.out.println("AQUA_HORN open practice="+practice);
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e){
        if(input==null||e.getScrollDeltaY()==0||Minecraft.getInstance().screen!=null)return;
        e.setCanceled(true);
        band=net.minecraft.util.Mth.clamp(band+(e.getScrollDeltaY()>0?1:-1),0,HornEchoGuide.OPEN.length-1);
    }
    private static boolean breath(Minecraft mc){
        return GLFW.glfwGetMouseButton(mc.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_LEFT)==GLFW.GLFW_PRESS;
    }
    private static int key(Minecraft mc,int glfw,int bit){
        return GLFW.glfwGetKey(mc.getWindow().getWindow(),glfw)==GLFW.GLFW_PRESS?bit:0;
    }
    private static void close(){
        if(input!=null){
            input.suspend();
            if(TRACE)System.out.println("AQUA_HORN close");
        }
        input=null;stack=null;level=null;tone=null;
        paused=false;traceReleasePending=false;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(input==null)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.level!=level||mc.player.getMainHandItem()!=stack||!mc.player.isAlive()||mc.player.isSpectator()){
            close();return;
        }
        if(mc.screen!=null||!mc.isWindowActive()){
            if(!paused){
                paused=true;
                if(TRACE)System.out.println("AQUA_HORN suspend");
                input.suspend();
            }
            return;
        }
        HEADING.track(mc.player.getYRot());
        boolean attackDown=breath(mc);
        if(paused){
            paused=false;
            traceReleasePending=TRACE&&attackDown;
            if(TRACE)System.out.println("AQUA_HORN resume held="+attackDown);
        }
        if(traceReleasePending&&!attackDown){
            traceReleasePending=false;
            System.out.println("AQUA_HORN release-after-resume");
        }
        valves=key(mc,GLFW.GLFW_KEY_Z,1)|key(mc,GLFW.GLFW_KEY_X,2)|key(mc,GLFW.GLFW_KEY_C,4);
        if(countdown>0){if(--countdown==0&&attackDown)input.suspend();return;}
        var result=input.tick(band,valves,attackDown);
        if(TRACE&&result!=HornEchoPerformance.Result.NONE)
            System.out.println("AQUA_HORN judged="+result+" hits="+input.hits());
    }
    private static final class Note extends AbstractTickableSoundInstance {
        Note(String event){
            super(SoundEvent.createVariableRangeEvent(id(event)),SoundSource.PLAYERS,RandomSource.create());
            volume=.55f;pitch=1;looping=false;relative=false;attenuation=Attenuation.LINEAR;
        }
        void follow(){
            var p=Minecraft.getInstance().player;
            if(p==null){stop();return;}
            x=p.getX();y=p.getEyeY();z=p.getZ();
        }
        @Override public void tick(){follow();}
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        var mc=Minecraft.getInstance();
        if(input==null||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS||mc.level!=level||mc.player==null)return;
        float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var p=mc.player.getPosition(partial);
        var camera=e.getCamera().getPosition();
        PoseStack pose=new PoseStack();
        pose.translate(p.x-camera.x,p.y-camera.y+1.72,p.z-camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(-HEADING.render(partial)));pose.translate(0,0,3.1);pose.scale(-.0065f,-.0065f,.0065f);
        var buffers=mc.renderBuffers().bufferSource();
        int midi=HornEchoGuide.pitch(band,valves);
        text(mc,pose,buffers,"圆号   "+name(midi)+"   "+(band+1)+"层  "+buttons(valves),-14,tone==null?0xffe1cf9b:0xfffca859);
        var next=input.next();
        if(next!=null){
            text(mc,pose,buffers,countdown>0?"预备  "+((countdown+19)/20):
                "目标 "+name(next.concertMidi())+"  "+(next.band()+1)+"层  "+buttons(next.rotaryValves())+"    命中 "+input.hits()+"/10",
                0,0xffd1e1cb);
        }else text(mc,pose,buffers,input.hits()>0?"完成 "+input.hits()+"/10":"自由吹奏 / 练习已结束",0,0xffd1e1cb);
        if(next!=null&&countdown==0){
            var cue=input.breathCue();
            String timing=switch(cue){
                case WAIT -> "等拍";
                case START -> "现在吹";
                case HOLD -> "稳住气息";
                case RELEASE -> "现在松键";
                case RESET -> "先松键，再按谱吹";
                case MISSED -> "错过起音，准备下一拍";
                case COMPLETE -> "";
            };
            int color=switch(cue){
                case START, RELEASE -> 0xffffce76;
                case HOLD -> 0xffd1e1cb;
                case RESET, MISSED -> 0xfff5a19a;
                default -> 0xffb8d1cd;
            };
            text(mc,pose,buffers,timing,14,color);
        }
        text(mc,pose,buffers,"左键吹气 · 滚轮换层 · Z / X / C 转阀 · 右键退出",28,0xffb8d1cd);
        buffers.endBatch();
    }
    private static String buttons(int info){
        return info==0?"全松":((info&1)!=0?"Z ":"")+((info&2)!=0?"X ":"")+((info&4)!=0?"C":"");
    }
    private static String name(int midi){return NOTES[Math.floorMod(midi,12)]+(midi/12-1);}
    private static void text(Minecraft mc,PoseStack p,net.minecraft.client.renderer.MultiBufferSource b,String s,int y,int color){
        mc.font.drawInBatch(s,-mc.font.width(s)/2f,y,color,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,15728880);
    }
    private HornClient(){}
}

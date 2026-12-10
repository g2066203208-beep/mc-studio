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
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class TromboneClient {
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.tromboneTrace");
    private static final int[] GUIDE={1,4,7,4,1};
    private static boolean active,armed,free;
    private static float originYaw;
    private static Object level,stack;
    private static int partial,goal,dwell;
    private static double reach,note;
    private static SlideTone tone;
    private static ResourceLocation id(String p){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,p);}
    private static ResourceLocation sound(int midi){return id("trombone.live."+midi);}
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(m.player==null||m.level==null||m.screen!=null||m.player.isSpectator())return;
        int button=e.getButton();
        if(active&&level==m.level){
            if(button<=2)e.setCanceled(true);
            if((button==1||button==2)&&e.getAction()==GLFW.GLFW_PRESS)close(m);
        }else if(button==1&&e.getAction()==GLFW.GLFW_PRESS&&
            id("trombone").equals(BuiltInRegistries.ITEM.getKey(m.player.getMainHandItem().getItem()))&&
            m.hitResult!=null&&m.hitResult.getType()==HitResult.Type.MISS){
            e.setCanceled(true);
            for(int i=40;i<=58;i++)if(m.getSoundManager().getSoundEvent(sound(i))==null){
                m.player.displayClientMessage(Component.literal("长号实录音源未装齐"),true);return;
            }
            active=true;armed=false;free=Screen.hasShiftDown();level=m.level;stack=m.player.getMainHandItem();
            originYaw=m.player.getYRot();partial=0;goal=0;dwell=0;reach=0;note=TromboneSlide.note(0,0);
            if(TRACE)System.out.println("AQUA_TROMBONE open free="+free);
        }
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e){
        var m=Minecraft.getInstance();
        if(!active||m.screen!=null||level!=m.level||e.getScrollDeltaY()==0)return;
        e.setCanceled(true);
        partial=TromboneSlide.partial(partial+(e.getScrollDeltaY()>0?1:-1));
    }
    private static void release(Minecraft m){
        if(tone==null)return;
        m.getSoundManager().stop(tone);tone=null;
        if(TRACE)System.out.println("AQUA_TROMBONE off");
    }
    private static void close(Minecraft m){
        release(m);active=false;stack=null;level=null;
        if(TRACE)System.out.println("AQUA_TROMBONE close");
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!active)return;
        var m=Minecraft.getInstance();
        if(m.player==null||m.level!=level||stack!=m.player.getMainHandItem()||!m.player.isAlive()||m.player.isSpectator()){close(m);return;}
        if(m.screen!=null||!m.isWindowActive()){release(m);armed=false;dwell=0;return;}
        reach=TromboneSlide.reach(Mth.wrapDegrees(m.player.getYRot()-originYaw));
        note=TromboneSlide.note(partial,reach);
        boolean gate=GLFW.glfwGetMouseButton(m.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_LEFT)==GLFW.GLFW_PRESS;
        if(!armed){armed=!gate;return;}
        if(!gate){dwell=0;release(m);return;}
        if(tone==null||tone.register!=partial){
            boolean legato=tone!=null;
            if(legato)m.getSoundManager().stop(tone);
            tone=new SlideTone(partial,TromboneSlide.sample(note));
            tone.update();m.getSoundManager().play(tone);
            if(TRACE)System.out.printf(java.util.Locale.ROOT,"AQUA_TROMBONE %s partial=%d sample=%d note=%.3f pos=%.3f%n",
                  legato?"register":"on",partial,tone.recording,note,TromboneSlide.position(reach));
        }else if(TRACE&&m.level.getGameTime()%6==0){
            System.out.printf(java.util.Locale.ROOT,"AQUA_TROMBONE glide partial=%d sample=%d note=%.3f pos=%.3f%n",
                partial,tone.recording,note,TromboneSlide.position(reach));
        }
        if(!free&&goal<GUIDE.length&&partial==0&&Math.abs(TromboneSlide.position(reach)-GUIDE[goal])<.28){
            if(++dwell>=5){
                if(TRACE)System.out.println("AQUA_TROMBONE catch pos="+GUIDE[goal]);
                goal++;dwell=0;
            }
        }else dwell=0;
    }
    private static final class SlideTone extends AbstractTickableSoundInstance {
        final int register,recording;
        float centsPitch=1;
        SlideTone(int register,int recording){
            super(SoundEvent.createVariableRangeEvent(sound(recording)),SoundSource.PLAYERS,RandomSource.create());
            this.register=register;this.recording=recording;
            relative=true;attenuation=Attenuation.NONE;looping=true;delay=0;
            centsPitch=TromboneSlide.ratio(note,recording);
        }
        void update(){
            float aim=TromboneSlide.ratio(note,recording);
            centsPitch += (aim-centsPitch)*.82f;
            pitch=centsPitch;volume=.34f;
        }
        @Override public void tick(){update();}
    }
    private static final double Z=3.15, Y=1.38, A=.42, LENGTH=1.98;
    private static double x(double travel){return A-LENGTH*travel;}
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        var m=Minecraft.getInstance();
        if(!active||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS||m.level!=level||m.player==null)return;
        var dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var cam=e.getCamera().getPosition();
        var body=m.player.getPosition(dt);
        var p=new PoseStack();p.translate(body.x-cam.x,body.y-cam.y,body.z-cam.z);p.mulPose(Axis.YP.rotationDegrees(-originYaw));
        var bs=m.renderBuffers().bufferSource();var v=bs.getBuffer(RenderType.debugQuads());
        // Brass inner and outer tubes. The away end actually travels with the player's hand.
        for(double yy:new double[]{Y,Y+.15}){
            ThereminClient.box(p,v,0x799a8c,x(1)-.07,yy-.012,Z-.006,x(0)+.05,yy+.013,Z+.018);
            ThereminClient.box(p,v,tone==null?0xcfa562:0xffce82,x(reach)-.10,yy-.022,Z-.034,x(0)+.11,yy+.023,Z+.010);
        }
        double h=x(reach);
        ThereminClient.box(p,v,0xf7bb68,h-.065,Y-.038,Z-.046,h-.026,Y+.192,Z+.026);
        for(int n=1;n<=7;n++){
            double sx=x(TromboneSlide.reachAt(n));
            boolean wanted=!free&&goal<GUIDE.length&&n==GUIDE[goal];
            ThereminClient.box(p,v,wanted?0xffa674:0x5f9a9d,sx-.022,Y-.098,Z-.025,sx+.022,Y-.073,Z+.015);
        }
        if(!free&&goal<GUIDE.length){
            double target=x(TromboneSlide.reachAt(GUIDE[goal]));
            p.pushPose();p.translate(target,Y+.30+Math.sin((m.level.getGameTime()+dt)*.17)*.025,Z);
            var frames=PianoFish.MESHES.get(3);
            for(var f:frames.get(Math.floorMod((int)((m.level.getGameTime()+dt)*.65),frames.size())))
                ThereminClient.box(p,v,f.color(),(f.y()-.5)*.30,f.x()*.19,f.z()*.08,(f.Y()-.5)*.30,f.X()*.19,f.Z()*.08);
            p.popPose();
        }
        bs.endBatch(RenderType.debugQuads());
        for(int n=1;n<=7;n++)label(m,p,bs,Integer.toString(n),x(TromboneSlide.reachAt(n)),Y-.15,0xffbfe4d8);
        String status=(free?"自由演奏":goal>=GUIDE.length?"练习完成":("鱼标 "+(goal+1)+"/"+GUIDE.length))
                        +"   "+(partial==0?"低":partial==1?"中":"高")+"声区   "+TromboneSlide.name(TromboneSlide.sample(note));
        label(m,p,bs,status,-.61,1.97,0xffffdeb0);
        label(m,p,bs,"左键吹 · 向右伸滑管 · 滚轮换声区",- .61,1.15,0xffc1ebdf);
        bs.endBatch();
    }
    private static void label(Minecraft m,PoseStack p,MultiBufferSource.BufferSource b,String s,double x,double y,int c){
        p.pushPose();p.translate(x,y,Z-.05);p.scale(-.0065f,-.0065f,.0065f);
        m.font.drawInBatch(s,-m.font.width(s)/2f,-3,c,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,15728880);p.popPose();
    }
    private TromboneClient(){}
}

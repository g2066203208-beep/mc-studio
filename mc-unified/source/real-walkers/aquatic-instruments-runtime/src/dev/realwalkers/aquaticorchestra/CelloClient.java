package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.realwalkers.aquaticorchestra.piano.PianoFish;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class CelloClient {
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.celloTrace");
    private static final int[] GUIDE={0,1,2,3,2,1,0};
    private static final double Z=2.85,H=1.62,HALF=1.25;
    private static final int[] finger=new int[4];
    private static final CelloBow bow=new CelloBow();
    private static boolean active,free,armed;
    private static Object level,stack;
    private static float yaw,pitch;
    private static double previous;
    private static int lane,goal,dwell;
    private static Tone tone;

    private static ResourceLocation id(String p){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,p);}
    private static ResourceLocation sample(int s,int f){return id("cello.bow."+s+"."+f);}
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(m.level==null||m.player==null||m.screen!=null||m.player.isSpectator())return;
        int button=e.getButton();
        if(active&&m.level==level&&stack==m.player.getMainHandItem()){
            if(button<=2)e.setCanceled(true);
            if((button==1||button==2)&&e.getAction()==GLFW.GLFW_PRESS)close(m);
        }else if(button==1&&e.getAction()==GLFW.GLFW_PRESS&&
            id("cello").equals(BuiltInRegistries.ITEM.getKey(m.player.getMainHandItem().getItem()))&&
            m.hitResult!=null&&m.hitResult.getType()==HitResult.Type.MISS){
            e.setCanceled(true);
            for(int s=0;s<4;s++)for(int f=0;f<CelloBow.MIDI[s].length;f++)
                if(m.getSoundManager().getSoundEvent(sample(s,f))==null){
                    m.player.displayClientMessage(Component.literal("大提琴弓奏实录未装齐"),true);return;
                }
            active=true;armed=false;free=Screen.hasShiftDown();level=m.level;stack=m.player.getMainHandItem();
            yaw=m.player.getYRot();pitch=Mth.clamp(m.player.getXRot(),-30,30);lane=-1;goal=0;dwell=0;previous=0;
            java.util.Arrays.fill(finger,0);bow.reset();
            if(TRACE)System.out.println("AQUA_CELLO open free="+free);
        }
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e){
        var m=Minecraft.getInstance();
        if(!active||m.level!=level||m.player==null||stack!=m.player.getMainHandItem()||m.screen!=null||e.getScrollDeltaY()==0)return;
        e.setCanceled(true);
        if(lane<0)return;
        finger[lane]=CelloBow.finger(lane,finger[lane]+(e.getScrollDeltaY()>0?1:-1));
        if(TRACE)System.out.println("AQUA_CELLO finger s="+lane+" f="+finger[lane]);
    }
    private static void stop(Minecraft m,String reason){
        if(tone==null)return;
        m.getSoundManager().stop(tone);tone=null;
        if(TRACE)System.out.println("AQUA_CELLO off "+reason);
    }
    private static void close(Minecraft m){stop(m,"close");active=false;level=null;stack=null;bow.reset();}
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!active)return;
        var m=Minecraft.getInstance();
        if(m.player==null||m.level!=level||stack!=m.player.getMainHandItem()||!m.player.isAlive()||m.player.isSpectator()){
            close(m);return;
        }
        if(m.screen!=null||!m.isWindowActive()){stop(m,"unfocused");bow.reset();armed=false;dwell=0;return;}
        double turn=Mth.wrapDegrees(m.player.getYRot()-yaw);
        lane=CelloBow.string(m.player.getXRot()-pitch,lane);
        boolean held=GLFW.glfwGetMouseButton(m.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_LEFT)==GLFW.GLFW_PRESS;
        if(!armed){armed=!held;previous=turn;return;}
        boolean sounding=bow.bow(held,lane,previous,turn);
        previous=turn;
        if(!sounding){stop(m,held?(lane<0?"off string":"bow still"):"released");dwell=0;return;}
        int f=finger[lane];
        if(tone==null||tone.string!=lane||tone.finger!=f){
            stop(m,"changed");tone=new Tone(lane,f);tone.tick();m.getSoundManager().play(tone);
            if(TRACE)System.out.println("AQUA_CELLO on s="+lane+" f="+f+" midi="+CelloBow.MIDI[lane][f]);
        }
        if(!free&&goal<GUIDE.length&&lane==GUIDE[goal]&&f==0){
            if(++dwell>=4){
                if(TRACE)System.out.println("AQUA_CELLO catch "+goal+" s="+lane);
                goal++;dwell=0;
            }
        }else dwell=0;
    }
    private static final class Tone extends AbstractTickableSoundInstance{
        final int string,finger;
        Tone(int s,int f){
            super(SoundEvent.createVariableRangeEvent(sample(s,f)),SoundSource.PLAYERS,RandomSource.create());
            string=s;finger=f;
            relative=true;attenuation=Attenuation.NONE;looping=true;
        }
        @Override public void tick(){volume=bow.pressure();pitch=1f;}
    }
    private static double y(int i){return H-Z*Math.tan(Math.toRadians(pitch+CelloBow.ANGLE[i]));}
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(!active||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var m=Minecraft.getInstance();
        if(m.level!=level||m.player==null)return;
        float dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var body=m.player.getPosition(dt);var eye=e.getCamera().getPosition();
        var p=new PoseStack();p.translate(body.x-eye.x,body.y-eye.y,body.z-eye.z);p.mulPose(Axis.YP.rotationDegrees(-yaw));
        var bs=m.renderBuffers().bufferSource();
        p.pushPose();p.translate(-1.47,(y(0)+y(3))*.5-.11,Z+.14);p.mulPose(Axis.YP.rotationDegrees(-27));
        p.scale(.94f,1.24f,.94f);
        m.getItemRenderer().renderStatic(m.player.getMainHandItem(),ItemDisplayContext.NONE,
            0x00e000e0,OverlayTexture.NO_OVERLAY,p,bs,m.level,0);
        p.popPose();bs.endBatch();
        var v=bs.getBuffer(RenderType.debugQuads());
        int target=free||goal>=GUIDE.length?-1:GUIDE[goal];
        for(int i=0;i<4;i++){
            double a=y(i);
            int c=tone!=null&&tone.string==i?0xffca87:i==lane?0x9feee1:i==target?0xeaf0b5:0x608e88;
            ThereminClient.box(p,v,c,-HALF,a-.008,Z,HALF,a+.008,Z+.022);
            for(double x:new double[]{-HALF,HALF})
                ThereminClient.box(p,v,c,x-.022,a-.029,Z-.014,x+.022,a+.029,Z+.043);
        }
        double bx=-HALF*CelloBow.rail(previous)/CelloBow.WIDTH;
        if(lane>=0){
            int c=tone!=null?0xffcf8a:0xb1e5d8;
            ThereminClient.box(p,v,0x9b6c4a,bx-.010,y(lane)-.086,Z-.075,bx+.015,y(lane)+.16,Z-.043);
            ThereminClient.box(p,v,c,bx-.023,y(lane)-.042,Z-.10,bx+.029,y(lane)+.042,Z-.06);
        }
        if(target>=0){
            p.pushPose();p.translate(-.96,y(target)+.116,Z);
            var frames=PianoFish.MESHES.get(3);
            for(var f:frames.get(Math.floorMod((int)((m.level.getGameTime()+dt)*.68),frames.size())))
                ThereminClient.box(p,v,f.color(),(f.y()-.5)*.29,f.x()*.20,f.z()*.07,(f.Y()-.5)*.29,f.X()*.20,f.Z()*.07);
            p.popPose();
        }
        bs.endBatch(RenderType.debugQuads());
        for(int i=0;i<4;i++)label(m,p,bs,CelloBow.STRING[i]+" 弦  "+CelloBow.note(CelloBow.MIDI[i][finger[i]]),-.82,y(i)-.070,i==lane?0xffeefff2:0xffbdcec8);
        label(m,p,bs,"大提琴  ·  "+(free?"自由运弓":target<0?"练习完成":(goal+1)+" / "+GUIDE.length),0,y(3)+.250,0xffffdeb0);
        label(m,p,bs,"上下换弦 · 按左键横拉 · 滚轮按弦",0,y(0)-.18,0xffbde8dc);
        bs.endBatch();
    }
    private static void label(Minecraft m,PoseStack p,MultiBufferSource.BufferSource bs,String s,double x,double y,int c){
        p.pushPose();p.translate(x,y,Z-.025);p.scale(-.0061f,-.0061f,.0061f);
        m.font.drawInBatch(s,-m.font.width(s)/2f,-3,c,false,p.last().pose(),bs,Font.DisplayMode.NORMAL,0,15728880);p.popPose();
    }
    private CelloClient(){}
}

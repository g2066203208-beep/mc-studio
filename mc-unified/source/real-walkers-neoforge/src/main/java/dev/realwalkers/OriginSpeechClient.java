package dev.realwalkers;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector4f;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
final class OriginSpeechClient {
    private record Bubble(OriginSpeech.Say say,ClientLevel level,long end){}
    private record Hit(int x,int y,int w,int h,int token,boolean hot){}
    private static Bubble bubble;private static Hit hit;private static float sx,sy;private static long projected;
    private OriginSpeechClient(){}
    static void show(OriginSpeech.Say p){
        var m=Minecraft.getInstance();if(m.level!=null){bubble=new Bubble(p,m.level,m.level.getGameTime()+p.ticks());hit=null;}
    }
    @SubscribeEvent static void project(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES)return;
        projected=0;var m=Minecraft.getInstance();var b=bubble;
        if(b==null||m.level!=b.level||m.level.getGameTime()>b.end||m.player==null||m.options.hideGui)return;
        var actor=m.level.getEntity(b.say.entity());
        if(actor==null||m.player.distanceToSqr(actor)>102)return;
        var anchor=actor.getPosition(e.getPartialTick().getGameTimeDeltaPartialTick(true)).add(0,actor.getBbHeight()+.28,0);
        var eye=e.getCamera().getPosition();
        if(m.level.clip(new ClipContext(eye,anchor,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,m.player)).getType()!=HitResult.Type.MISS)return;
        var p=anchor.subtract(eye);var cam=e.getCamera();
        var left=cam.getLeftVector();var up=cam.getUpVector();var front=cam.getLookVector();
        float x=-(float)(p.x*left.x+p.y*left.y+p.z*left.z),y=(float)(p.x*up.x+p.y*up.y+p.z*up.z),z=-(float)(p.x*front.x+p.y*front.y+p.z*front.z);
        var clip=e.getProjectionMatrix().transform(new Vector4f(x,y,z,1));
        if(clip.w<=.1f)return;sx=.5f+.5f*clip.x/clip.w;sy=.5f-.5f*clip.y/clip.w;
        if(sx<.02f||sx>.98f||sy<.06f||sy>.99f)return;projected=System.nanoTime();
    }
    @SubscribeEvent static void render(RenderGuiEvent.Post e){
        hit=null;var m=Minecraft.getInstance();var b=bubble;
        if(b==null||m.level!=b.level||System.nanoTime()-projected>250_000_000L||m.screen!=null)return;
        var g=e.getGuiGraphics();int W=Math.min(196,g.guiWidth()-16);
        var lines=m.font.split(Component.literal(b.say.text()),W-20);
        if(lines.isEmpty())return;
        int a=Math.round(sx*g.guiWidth()),tip=Math.round(sy*g.guiHeight()),rows=Math.min(6,lines.size());
        boolean choice=!b.say.button().isBlank();int H=rows*10+(choice?23:11);
        int x=Math.clamp(a-W/2,4,g.guiWidth()-W-4),y=Math.max(4,tip-H-6);
        int btnY=y+rows*10+7;int cx=g.guiWidth()/2,cy=g.guiHeight()/2;
        boolean over=choice&&cx>=x&&cx<x+W&&cy>=y&&cy<y+H+6;
        int shadow=0xf0272030,border=b.say.style()==0?0xffb99a57:0xff846749,paper=b.say.style()==0?0xfff3e6c8:0xffead4a3;
        g.fill(x+4,y+H,x+W-2,y+H+2,shadow);
        g.fill(x+2,y,x+W-2,y+H,border);g.fill(x,y+2,x+W,y+H-2,border);
        g.fill(x+2,y+2,x+W-2,y+H-2,paper);
        int tail=Math.clamp(a,x+8,x+W-9);
        g.fill(tail-4,y+H-2,tail+5,y+H+1,border);g.fill(tail-2,y+H,tail+3,y+H+3,border);
        g.fill(tail-1,y+H+2,tail+2,y+H+5,border);g.fill(tail-2,y+H-2,tail+3,y+H,paper);
        g.fill(x+5,y+5,x+7,y+7,border);g.fill(x+W-7,y+5,x+W-5,y+7,border);
        for(int i=0;i<rows;i++)g.drawString(m.font,lines.get(i),x+10,y+6+i*10,0xff332b2d,false);
        if(choice){
            g.fill(x+8,btnY,x+W-8,btnY+13,over?0xff654b32:0xffc6a778);
            g.drawCenteredString(m.font,b.say.button()+"  ▸",x+W/2,btnY+2,over?0xffffe2a4:0xffffffff);
            hit=new Hit(x,y,W,H,b.say.token(),over);
        }
    }
    @SubscribeEvent static void use(InputEvent.InteractionKeyMappingTriggered e){
        var h=hit;if(h==null||!h.hot||!e.isUseItem()||e.getHand()!=InteractionHand.MAIN_HAND||Minecraft.getInstance().screen!=null)return;
        e.setCanceled(true);e.setSwingHand(false);
        PacketDistributor.sendToServer(new OriginSpeech.Click(h.token));hit=null;
    }
}

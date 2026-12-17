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
import net.neoforged.bus.api.EventPriority;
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
        if(actor==null||m.player.distanceToSqr(actor)>146)return;
        var anchor=actor.getPosition(e.getPartialTick().getGameTimeDeltaPartialTick(true)).add(0,actor.getBbHeight()+.28,0);
        var eye=e.getCamera().getPosition();
        if(m.level.clip(new ClipContext(eye,anchor,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,m.player)).getType()!=HitResult.Type.MISS)return;
        var p=anchor.subtract(eye);var cam=e.getCamera();
        var left=cam.getLeftVector();var up=cam.getUpVector();var front=cam.getLookVector();
        float x=-(float)(p.x*left.x+p.y*left.y+p.z*left.z),y=(float)(p.x*up.x+p.y*up.y+p.z*up.z),z=-(float)(p.x*front.x+p.y*front.y+p.z*front.z);
        var clip=e.getProjectionMatrix().transform(new Vector4f(x,y,z,1));
        if(clip.w<=.1f)return;sx=.5f+.5f*clip.x/clip.w;sy=.5f-.5f*clip.y/clip.w;
        if(!OriginSpeechLayout.inFront(sx,sy,clip.w))return;projected=System.nanoTime();
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) static void render(RenderGuiEvent.Post e){
        hit=null;var m=Minecraft.getInstance();var b=bubble;
        if(b==null||m.level!=b.level||System.nanoTime()-projected>250_000_000L||m.screen!=null)return;
        var g=e.getGuiGraphics();int max=Math.min(144,g.guiWidth()-16);
        var lines=m.font.split(Component.literal(b.say.text()),max-16);
        if(lines.isEmpty())return;
        int rows=Math.min(6,lines.size());
        int widest=0;for(int i=0;i<rows;i++)widest=Math.max(widest,m.font.width(lines.get(i)));
        int W=Math.clamp(widest+16,32,max),H=rows*10+10;
        var box=OriginSpeechLayout.place(sx,sy,g.guiWidth(),g.guiHeight(),W,H);
        int x=box.x(),y=box.y(),tail=box.tail(),cx=g.guiWidth()/2,cy=g.guiHeight()/2;
        boolean choice=!b.say.button().isBlank();
        boolean over=choice&&box.contains(cx,cy);
        int outline=over?0xff364c55:0xff282d38;
        int paper=over?(b.say.style()==0?0xffe1f0f0:0xfff7ebca):
            (b.say.style()==0?0xfff2f4ee:0xfff1e6cf);
        g.flush();g.pose().pushPose();g.pose().translate(0,0,420);
        // One continuous paper silhouette. No interior button, badge, horizontal rule, or instruction row.
        g.fill(x+4,y+H,x+W-1,y+H+2,0x70401927);
        g.fill(x+2,y,x+W-2,y+H,outline);g.fill(x,y+2,x+W,y+H-2,outline);
        g.fill(x+2,y+1,x+W-2,y+H-1,paper);g.fill(x+1,y+2,x+W-1,y+H-2,paper);
        if(box.docked()){
            g.fill(tail-4,y-1,tail+5,y+1,outline);g.fill(tail-2,y-3,tail+3,y,outline);
            g.fill(tail-1,y-4,tail+2,y-2,outline);g.fill(tail-2,y,tail+3,y+1,paper);
        }else{
            g.fill(tail-4,y+H-1,tail+5,y+H+1,outline);g.fill(tail-2,y+H,tail+3,y+H+3,outline);
            g.fill(tail-1,y+H+2,tail+2,y+H+5,outline);g.fill(tail-2,y+H-1,tail+3,y+H,paper);
        }
        for(int i=0;i<rows;i++)g.drawString(m.font,lines.get(i),x+8,y+5+i*10,0xff252933,false);
        if(choice)hit=new Hit(x,y,W,H,b.say.token(),over);
        g.flush();g.pose().popPose();
    }
    @SubscribeEvent static void use(InputEvent.InteractionKeyMappingTriggered e){
        var h=hit;if(h==null||!h.hot||!(e.isUseItem()||e.isAttack())||e.getHand()!=InteractionHand.MAIN_HAND||Minecraft.getInstance().screen!=null)return;
        e.setCanceled(true);e.setSwingHand(false);
        PacketDistributor.sendToServer(new OriginSpeech.Click(h.token));hit=null;
    }
}

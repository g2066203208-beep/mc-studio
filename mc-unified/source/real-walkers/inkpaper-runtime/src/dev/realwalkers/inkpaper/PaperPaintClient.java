package dev.realwalkers.inkpaper;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;

/** Local-only block-ink and radial-palette proof. No world writes or survival unlocks. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class PaperPaintClient {
    private static final boolean LAB=Boolean.getBoolean("realwalkers.inkPaperPreviewLab");
    private static final int GRID=16,MAX_MARKS=4096;
    private static final int[] RGB={0xe6d34e,0xe5a237,0xcb5137,0xbc537a,0x435d9f,0x2b7487};
    private static final String[] NAMES={"柠檬黄","暖黄","朱红","玫瑰红","群青","酞菁蓝"};
    private static final LinkedHashMap<Mark,Integer> MARKS=new LinkedHashMap<>();
    private static Object level,localPlayer;
    private static Mark last;
    private static int chosen;
    private record Mark(BlockPos block,Direction face,int u,int v) {}
    private static boolean held(Minecraft m){
        if(m.player==null||m.level==null||!m.hasSingleplayerServer()||m.player.isSpectator())return false;
        var right=m.player.getMainArm()==HumanoidArm.RIGHT?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND;
        var left=right==InteractionHand.MAIN_HAND?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
        return BuiltInRegistries.ITEM.getKey(m.player.getItemInHand(right).getItem()).equals(PaperPaintItems.BRUSH)
            &&BuiltInRegistries.ITEM.getKey(m.player.getItemInHand(left).getItem()).equals(PaperPaintItems.PALETTE);
    }
    @SubscribeEvent public static void input(InputEvent.InteractionKeyMappingTriggered e){
        if(!LAB||e.isCanceled())return;
        var m=Minecraft.getInstance();
        if(m.screen!=null||!held(m))return;
        if(e.isUseItem()){
            last=null;e.setCanceled(true);e.setSwingHand(false);
            m.setScreen(new Wheel());
            LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER palette wheel opened right-hand-brush left-hand-palette");
        }else if(e.isAttack()){
            e.setCanceled(true);e.setSwingHand(false);paint(m);
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!LAB)return;
        var m=Minecraft.getInstance();
        if(level!=m.level||localPlayer!=m.player){
            MARKS.clear();last=null;chosen=0;level=m.level;localPlayer=m.player;
        }
        if(m.screen==null&&m.options.keyAttack.isDown()&&held(m))paint(m);else last=null;
    }
    private static void paint(Minecraft m){
        if(!(m.hitResult instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK){last=null;return;}
        var b=hit.getBlockPos();
        if(!m.level.getBlockState(b).isFaceSturdy(m.level,b,hit.getDirection())){last=null;return;}
        var a=hit.getLocation();var face=hit.getDirection();
        int u=cell(face.getAxis()==Direction.Axis.X?a.z-b.getZ():a.x-b.getX());
        int v=cell(face.getAxis()==Direction.Axis.Y?a.z-b.getZ():a.y-b.getY());
        var now=new Mark(b.immutable(),face,u,v);
        if(now.equals(last))return;
        if(last!=null&&last.block.equals(now.block)&&last.face==now.face){
            int steps=Math.max(Math.abs(last.u-u),Math.abs(last.v-v));
            for(int i=1;i<=steps;i++){
                double s=i/(double)steps;
                mark(new Mark(now.block,face,(int)Math.round(last.u+(u-last.u)*s),(int)Math.round(last.v+(v-last.v)*s)));
            }
        }else mark(now);
        if(last==null)LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER brush start selected={} block={} face={}",chosen,b,face);
        last=now;
    }
    private static int cell(double v){return Math.clamp((int)Math.floor(v*GRID),0,GRID-1);}
    private static void mark(Mark key){
        MARKS.put(key,RGB[chosen]);
        if(MARKS.size()>MAX_MARKS)MARKS.pollFirstEntry();
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(!LAB||MARKS.isEmpty()||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var m=Minecraft.getInstance();
        if(m.level!=level||m.level==null)return;
        var eye=e.getCamera().getPosition();var p=new PoseStack();
        p.translate(-eye.x,-eye.y,-eye.z);
        var b=m.renderBuffers().bufferSource();var type=RenderType.debugQuads();var buf=b.getBuffer(type);
        for(var entry:MARKS.entrySet()){
            var q=entry.getKey();
            if(q.block.distToCenterSqr(eye)>48*48||!m.level.hasChunkAt(q.block)||
                !m.level.getBlockState(q.block).isFaceSturdy(m.level,q.block,q.face))continue;
            double u=q.u/(double)GRID,v=q.v/(double)GRID,w=1./GRID;
            int rgb=entry.getValue();var n=new Vec3(q.face.getStepX(),q.face.getStepY(),q.face.getStepZ());
            Vec3 a=point(q,u,v),bb=point(q,u+w,v),c=point(q,u+w,v+w),d=point(q,u,v+w);
            var vertices=bb.subtract(a).cross(d.subtract(a)).dot(n)>0?new Vec3[]{a,bb,c,d}:new Vec3[]{d,c,bb,a};
            for(var k:vertices)buf.addVertex(p.last(),(float)k.x,(float)k.y,(float)k.z).setColor(rgb>>16&255,rgb>>8&255,rgb&255,255);
        }
        b.endBatch(type);
    }
    private static Vec3 point(Mark q,double u,double v){
        final double n=q.face.getAxisDirection()==Direction.AxisDirection.POSITIVE?1.002:-.002;
        double x=q.block.getX(),y=q.block.getY(),z=q.block.getZ();
        return switch(q.face.getAxis()){
            case X->new Vec3(x+n,y+v,z+u);
            case Y->new Vec3(x+u,y+n,z+v);
            case Z->new Vec3(x+u,y+v,z+n);
        };
    }
    private static final class Wheel extends Screen {
        private static final int OUTER=68,INNER=28;
        Wheel(){super(Component.literal("颜料调色板"));}
        @Override public boolean isPauseScreen(){return false;}
        private static int swatch(double x,double y){
            double length=x*x+y*y;
            if(length<INNER*INNER||length>OUTER*OUTER)return -1;
            double phase=(Math.toDegrees(Math.atan2(y,x))+90+30+360)%360;
            return (int)(phase/60);
        }
        @Override public void render(GuiGraphics g,int mx,int my,float delta){
            int x0=width/2,y0=height/2;
            int hovered=swatch(mx-x0,my-y0),focus=hovered<0?chosen:hovered;
            for(int y=-OUTER;y<OUTER;y+=2)for(int x=-OUTER;x<OUTER;x+=2){
                int pick=swatch(x+1,y+1);
                if(pick<0)continue;
                int rgb=RGB[pick];
                if(pick==focus)rgb=((rgb&0xfefefe)>>>1)+0x727272;
                g.fill(x0+x,y0+y,x0+x+2,y0+y+2,0xff000000|rgb);
            }
            g.fill(x0-11,y0-14,x0+11,y0+6,0xff000000|RGB[focus]);
            g.drawCenteredString(font,NAMES[focus],x0,y0+11,0xfff4ead8);
            g.drawCenteredString(font,"左键选色  Esc 取消",x0,y0+OUTER+11,0xfff4ead8);
        }
        @Override public boolean mouseClicked(double x,double y,int button){
            if(button==1){onClose();return true;}
            if(button!=0)return false;
            int picked=swatch(x-width/2.,y-height/2.);
            if(picked<0)return false;
            chosen=picked;
            LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER palette selected swatch={}",chosen);
            onClose();return true;
        }
    }
    private PaperPaintClient(){}
}

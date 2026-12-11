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
import net.minecraft.world.level.ClipContext;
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
    private static final PaperCanvasLatch CANVAS_HOLD=new PaperCanvasLatch();
    private static final int BOARD_W=40,BOARD_H=24;
    private static final double HALF_WIDTH=.76,HALF_HEIGHT=.456;
    private static final int[] BOARD_PAINT=new int[BOARD_W*BOARD_H];
    private static Board board;
    private static Vec3 previousAir;
    private static boolean triedBoard;
    private static BoardDot previousBoardDot;
    private record Board(Vec3 center,Vec3 normal,Vec3 right){}
    private record BoardDot(int u,int v){}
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
            if(Screen.hasAltDown()){server(m,PaperScene::openDomain);return;}
            m.setScreen(new Wheel());
            LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER palette wheel opened right-hand-brush left-hand-palette");
        }else if(e.isAttack()){
            e.setCanceled(true);e.setSwingHand(false);if(Screen.hasControlDown())PaperStars.connectAtCrosshair(m);else paint(m);
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!LAB)return;
        var m=Minecraft.getInstance();
        if(level!=m.level||localPlayer!=m.player){
            MARKS.clear();java.util.Arrays.fill(BOARD_PAINT,0);last=null;chosen=0;level=m.level;localPlayer=m.player;
            CANVAS_HOLD.tick(false);board=null;previousBoardDot=null;
        }
        boolean dual=held(m);
        boolean deploy=CANVAS_HOLD.tick(dual&&m.options.keyShift.isDown());
        if(!deploy)triedBoard=false;
        if(deploy&&board==null&&!triedBoard){
            triedBoard=true;
            LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER CANVAS_REQUEST feet={} eye={} look={}",m.player.position(),m.player.getEyePosition(),m.player.getLookAngle());
            board=boardInFront(m);
            if(board!=null){
                var b=board; server(m,(p)->PaperScene.unfold(p,b.center,b.right,b.normal));
            }
            if(board!=null)LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER temporary canvas unfolded after 10 crouch ticks");
        }else if(!deploy&&board!=null){
            board=null;previousBoardDot=null;last=null;
            server(m,p->PaperScene.fold(p.getUUID()));
            LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER temporary canvas folded on crouch release");
        }
        if(m.screen==null&&m.options.keyAttack.isDown()&&dual&&!Screen.hasControlDown())paint(m);else{last=null;previousBoardDot=null;previousAir=null;}
    }
    private static void paint(Minecraft m){
        if(board!=null){paintBoard(m);return;}
        if(Screen.hasAltDown()){paintAir(m);return;}
        previousAir=null;
        if(!(m.hitResult instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK){last=null;return;}
        var b=hit.getBlockPos();
        if(!m.level.getBlockState(b).isFaceSturdy(m.level,b,hit.getDirection())){last=null;return;}
        var a=hit.getLocation();var face=hit.getDirection();
        int u=cell(face.getAxis()==Direction.Axis.X?a.z-b.getZ():a.x-b.getX());
        int v=cell(face.getAxis()==Direction.Axis.Y?a.z-b.getZ():a.y-b.getY());
        var now=new Mark(b.immutable(),face,u,v);
        if(now.equals(last))return;
        if(last==null||last.face!=now.face||plane(last)!=plane(now)||
            !PaperStroke.raster(globalU(last),globalV(last),globalU(now),globalV(now),GRID*2,(uu,vv)->{
                var q=globalToMark(now,uu,vv);
                if(m.level.hasChunkAt(q.block)&&m.level.getBlockState(q.block).isFaceSturdy(m.level,q.block,q.face))mark(q);
            }))mark(now);
        if(last==null)LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER brush start selected={} block={} face={}",chosen,b,face);
        last=now;
    }
    private static void server(Minecraft m,java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> change){
        var server=m.getSingleplayerServer();if(server==null||m.player==null)return;
        var owner=m.player.getUUID();var world=m.player.level().dimension();
        server.execute(()->{var p=server.getPlayerList().getPlayer(owner);
            if(p!=null&&p.serverLevel().dimension().equals(world))change.accept(p);
        });
    }
    private static void paintAir(Minecraft m){
        last=null;
        var start=m.player.getEyePosition();var raw=start.add(m.player.getLookAngle().scale(2.3));
        if(m.level.clip(new ClipContext(start,raw,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,m.player)).getType()!=HitResult.Type.MISS){previousAir=null;return;}
        var snap=new Vec3(Math.rint(raw.x*16)/16,Math.rint(raw.y*16)/16,Math.rint(raw.z*16)/16);
        if(snap.equals(previousAir))return;
        final int paint=chosen;var old=previousAir;previousAir=snap;
        server(m,p->{
            if(old==null||old.distanceToSqr(snap)>.25){PaperScene.dot(p,snap,paint);return;}
            int steps=(int)Math.ceil(old.distanceTo(snap)*16);
            for(int i=1;i<=steps;i++)PaperScene.dot(p,old.lerp(snap,i/(double)steps),paint);
        });
    }
    private static int plane(Mark m){return switch(m.face.getAxis()){
        case X->m.block.getX();case Y->m.block.getY();case Z->m.block.getZ();};}
    private static int globalU(Mark m){return GRID*(m.face.getAxis()==Direction.Axis.X?m.block.getZ():m.block.getX())+m.u;}
    private static int globalV(Mark m){return GRID*(m.face.getAxis()==Direction.Axis.Y?m.block.getZ():m.block.getY())+m.v;}
    private static Mark globalToMark(Mark face,int u,int v){
        int uu=Math.floorDiv(u,GRID),vv=Math.floorDiv(v,GRID),a=plane(face);
        var pos=switch(face.face.getAxis()){
            case X->new BlockPos(a,vv,uu);
            case Y->new BlockPos(uu,a,vv);
            case Z->new BlockPos(uu,vv,a);
        };
        return new Mark(pos,face.face,Math.floorMod(u,GRID),Math.floorMod(v,GRID));
    }
    private static int cell(double v){return Math.clamp((int)Math.floor(v*GRID),0,GRID-1);}
    private static void mark(Mark key){
        MARKS.put(key,RGB[chosen]);
        if(MARKS.size()>MAX_MARKS)MARKS.pollFirstEntry();
    }
    private static Board boardInFront(Minecraft m){
        double yaw=Math.toRadians(m.player.getYRot());
        var f=new Vec3(-Math.sin(yaw),0,Math.cos(yaw));
        var eye=m.player.getEyePosition();
        var center=eye.add(f.scale(1.6)).add(0,-.06,0);
        var n=f.reverse();var right=new Vec3(n.z,0,-n.x);
        for(double u:new double[]{-.80,0,.80})for(double v:new double[]{-.50,0,.50}){
            var corner=center.add(right.scale(u)).add(0,v,0);
            if(!m.level.hasChunkAt(BlockPos.containing(corner))){
                LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER CANVAS_REJECT unloaded corner={}",corner);return null;
            }
            var hit=m.level.clip(new ClipContext(eye,corner,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,m.player));
            if(hit.getType()!=HitResult.Type.MISS){
                LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER CANVAS_REJECT obstructed at={} corner={}",hit.getBlockPos(),corner);return null;
            }
        }
        return new Board(center,n,right);
    }
    private static void paintBoard(Minecraft m){
        var eye=m.player.getEyePosition();var f=m.player.getLookAngle();
        double den=f.dot(board.normal);
        if(den>=-.05){previousBoardDot=null;return;}
        double t=board.center.subtract(eye).dot(board.normal)/den;
        if(t<=0||t>4){previousBoardDot=null;return;}
        var hit=eye.add(f.scale(t));
        if(m.level.clip(new ClipContext(eye,hit,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,m.player)).getType()!=HitResult.Type.MISS){
            previousBoardDot=null;return;
        }
        var offset=hit.subtract(board.center);
        double u=offset.dot(board.right)/HALF_WIDTH,v=offset.y/HALF_HEIGHT;
        if(Math.abs(u)>=1||Math.abs(v)>=1){previousBoardDot=null;return;}
        int x=(int)((u+1)*.5*BOARD_W),y=(int)((v+1)*.5*BOARD_H);
        if(previousBoardDot==null){
            BOARD_PAINT[y*BOARD_W+x]=0xff000000|RGB[chosen];
            LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER temporary canvas brush start selected={}",chosen);
        }else{
            PaperStroke.raster(previousBoardDot.u,previousBoardDot.v,x,y,Math.max(BOARD_W,BOARD_H),
                (a,b)->BOARD_PAINT[b*BOARD_W+a]=0xff000000|RGB[chosen]);
        }
        previousBoardDot=new BoardDot(x,y);
    }
    private static void boardQuad(PoseStack p,com.mojang.blaze3d.vertex.VertexConsumer buf,Board page,
                                  double u1,double v1,double u2,double v2,double depth,int color){
        var c=page.center.add(page.normal.scale(depth));
        for(var v:new Vec3[]{c.add(page.right.scale(u1)).add(0,v1,0),c.add(page.right.scale(u2)).add(0,v1,0),
            c.add(page.right.scale(u2)).add(0,v2,0),c.add(page.right.scale(u1)).add(0,v2,0)}){
            buf.addVertex(p.last(),(float)v.x,(float)v.y,(float)v.z).setColor(color>>16&255,color>>8&255,color&255,255);
        }
    }
    private static void renderBoard(PoseStack p,com.mojang.blaze3d.vertex.VertexConsumer buf){
        if(board==null)return;

        for(int y=0;y<BOARD_H;y++)for(int x=0;x<BOARD_W;x++){
            int color=BOARD_PAINT[y*BOARD_W+x];
            if(color==0)continue;
            double u=HALF_WIDTH*(2.*x/BOARD_W-1),v=HALF_HEIGHT*(2.*y/BOARD_H-1);
            boardQuad(p,buf,board,u,v,u+2*HALF_WIDTH/BOARD_W,v+2*HALF_HEIGHT/BOARD_H,.009,color);
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(!LAB||(MARKS.isEmpty()&&board==null)||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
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
        renderBoard(p,buf);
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
        private record Band(int from,int to,int y,int swatch){}
        private static final java.util.List<Band> BANDS=makeBands();
        private static java.util.List<Band> makeBands(){
            var rings=new java.util.ArrayList<Band>();
            for(int y=-OUTER;y<OUTER;y+=2){
                int start=-OUTER,last=-1;
                for(int x=-OUTER;x<=OUTER;x+=2){
                    int value=x==OUTER?-1:swatch(x+1,y+1);
                    if(value==last)continue;
                    if(last>=0)rings.add(new Band(start,x,y,last));
                    start=x;last=value;
                }
            }
            return java.util.List.copyOf(rings);
        }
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
            for(var band:BANDS){
                int rgb=RGB[band.swatch];
                if(band.swatch==focus)rgb=((rgb&0xfefefe)>>>1)+0x727272;
                g.fill(x0+band.from,y0+band.y,x0+band.to,y0+band.y+2,0xff000000|rgb);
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

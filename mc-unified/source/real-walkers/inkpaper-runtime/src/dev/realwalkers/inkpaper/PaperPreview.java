package dev.realwalkers.inkpaper;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.slf4j.LoggerFactory;

/** Private opt-in rendering probe: does not alter collision, gameplay, or multiplayer state. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class PaperPreview {
    private static final boolean LAB=Boolean.getBoolean("realwalkers.inkPaperPreviewLab");
    private static final PlayerModelPart[] WEAR={PlayerModelPart.HAT,PlayerModelPart.JACKET,
        PlayerModelPart.RIGHT_SLEEVE,PlayerModelPart.LEFT_SLEEVE,PlayerModelPart.RIGHT_PANTS_LEG,PlayerModelPart.LEFT_PANTS_LEG};
    private static Object owner,world;
    private static Anchor anchor;
    private static boolean frontSeen,backSeen;
    private static Motion motion;
    private static WallWalk.Fold landed;
    private static Turn turn;
    private record Turn(WallWalk.Fold fold,boolean returning,long began) {}
    private static final double NORMAL_GAP=.013;
    private record Anchor(Direction normal, Vec3 p, WallWalk.Anchor surface) {}
    private record Motion(Anchor before,Anchor after,WallWalk.Change change,long began) {}
    private record Draw(Vec3 p,float yaw,float pitch,Vec3 normal) {
        Draw(Vec3 p,float yaw){this(p,yaw,0,Vec3.directionFromRotation(0,yaw));}
    }

    @SubscribeEvent public static void commands(RegisterClientCommandsEvent e){
        if(!LAB)return;
        var root=Commands.literal("inkpaper");
        root.then(Commands.literal("flat").executes(c->enable(false,c.getSource())));
        root.then(Commands.literal("wall").executes(c->enable(true,c.getSource())));
        for(var action:new String[]{"up","down","left","right"})
            root.then(Commands.literal(action).executes(c->advance(action,c.getSource())));
        root.then(Commands.literal("off").executes(c->{
            owner=null;world=null;anchor=null;motion=null;turn=null;landed=null;
            c.getSource().sendSuccess(()->Component.literal("已恢复立体"),false);return 1;
        }));
        e.getDispatcher().register(root);
    }
    private static int enable(boolean attach,net.minecraft.commands.CommandSourceStack source){
        var m=Minecraft.getInstance();var player=m.player;
        if(player==null||m.level==null)return 0;
        Anchor wall=null;
        if(attach){
            if(!(m.hitResult instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK||
                hit.getDirection().getAxis().isVertical()||
                hit.getLocation().distanceToSqr(player.getEyePosition())>6.25){
                source.sendFailure(Component.literal("请先看向近处的竖墙"));return 0;
            }
            var side=hit.getDirection();var cell=hit.getBlockPos();
            if(!m.level.getBlockState(cell).isFaceSturdy(m.level,cell,side)){
                source.sendFailure(Component.literal("该方块没有完整墙面"));return 0;
            }
            double px=side.getStepX()==0?player.getX():hit.getLocation().x;
            double pz=side.getStepZ()==0?player.getZ():hit.getLocation().z;
            var foot=new WallWalk.Cell(cell.getX(),Mth.floor(player.getY()),cell.getZ());
            var facing=WallWalk.Face.valueOf(side.name());
            wall=new Anchor(side,new Vec3(px+side.getStepX()*NORMAL_GAP,player.getY(),pz+side.getStepZ()*NORMAL_GAP),new WallWalk.Anchor(foot,facing));
        }
        frontSeen=backSeen=false;owner=player;world=m.level;anchor=wall;motion=null;turn=null;landed=null;
        source.sendSuccess(()->Component.literal(attach?"双面纸片：墙面对齐预览":"双面纸片：立体渲染已替换"),false);
        return 1;
    }
    private static int advance(String action,net.minecraft.commands.CommandSourceStack source){
        var m=Minecraft.getInstance();
        if(anchor==null||m.level==null||owner!=m.player||world!=m.level)return 0;
        if(motion!=null||turn!=null)return 0;
        var level=m.level;
        var cells=new WallWalk.World(){
            net.minecraft.core.BlockPos pos(WallWalk.Cell c){return new net.minecraft.core.BlockPos(c.x(),c.y(),c.z());}
            public boolean loaded(WallWalk.Cell c){return level.hasChunkAt(pos(c));}
            public boolean supports(WallWalk.Cell c,WallWalk.Face f){
                var p=pos(c);return level.getBlockState(p).isFaceSturdy(level,p,Direction.valueOf(f.name()));
            }
            public boolean air(WallWalk.Cell c){return level.getBlockState(pos(c)).getCollisionShape(level,pos(c)).isEmpty();}
        };
        if(landed!=null){
            boolean returns=landed.floor()==WallWalk.Face.UP?action.equals("down"):action.equals("up");
            if(!returns||!WallWalk.supportsFold(cells,landed)
                ||!landed.equals(WallWalk.fold(cells,anchor.surface(),landed.floor().y)))return 0;
            turn=new Turn(landed,true,System.nanoTime());return 1;
        }
        var current=anchor.surface();
        var step=(action.equals("up")||action.equals("down"))
            ?WallWalk.vertical(cells,current,action.equals("up")?1:-1)
            :WallWalk.advance(cells,current,action.equals("left")?1:-1);
        if(step.change()==WallWalk.Change.BLOCKED&&(action.equals("up")||action.equals("down"))){
            var fold=WallWalk.fold(cells,current,action.equals("up")?1:-1);
            if(fold!=null){
                turn=new Turn(fold,false,System.nanoTime());
                LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER fold start {}->{}",fold.wall(),fold.floor());
                return 1;
            }
        }
        if(step.change()==WallWalk.Change.BLOCKED||step.change()==WallWalk.Change.DETACHED){
            source.sendFailure(Component.literal("墙面不连续或被堵，纸片停下"));return 0;
        }
        var w=step.anchor().wall();var n=step.anchor().normal();
        var pos=new Vec3(w.x()+.5+n.x*(.5+NORMAL_GAP),
            anchor.p().y+w.y()-current.wall().y(),w.z()+.5+n.z*(.5+NORMAL_GAP));
        var target=new Anchor(Direction.valueOf(n.name()),pos,step.anchor());
        motion=new Motion(anchor,target,step.change(),System.nanoTime());
        LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER wall motion {} {} {}->{}",action,step.change(),anchor.normal(),target.normal());
        return 1;
    }
    private static Draw draw(Anchor a){
        if(turn!=null){
            var f=turn;double t=Math.min(1,(System.nanoTime()-f.began())/760_000_000.);
            double q=f.returning()?1-t:t;
            if(t>=1){
                turn=null;landed=f.returning()?null:f.fold();
                LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER fold end normal={}",landed==null?a.normal():landed.floor());
            }
            return folded(a,f.fold(),q);
        }
        if(landed!=null)return folded(a,landed,1);
        if(motion==null)return new Draw(a.p(),a.normal().toYRot());
        var q=motion;double t=Math.min(1,(System.nanoTime()-q.began())/700_000_000.);
        if(t>=1){
            anchor=q.after();motion=null;
            LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER wall end normal={} y={}",anchor.normal(),anchor.p().y);
            return new Draw(anchor.p(),anchor.normal().toYRot());
        }
        if(q.change()==WallWalk.Change.STRAIGHT)return new Draw(q.before().p().lerp(q.after().p(),t),q.before().normal().toYRot());
        var a1=q.before().surface();var b1=q.after().surface();
        double arc=Math.max(0,Math.min(1,(t-.4)/.28));
        var s=WallWalk.outerPose(a1,b1,arc,NORMAL_GAP);
        var arcPos=new Vec3(s.x(),q.before().p().y,s.z());
        if(t<.4)arcPos=q.before().p().lerp(arcPos,t/.4);
        if(t>.68)arcPos=arcPos.lerp(q.after().p(),(t-.68)/.32);
        float yaw=(float)Math.toDegrees(Math.atan2(-s.nx(),s.nz()));
        return new Draw(arcPos,yaw);
    }

    private static Draw folded(Anchor a,WallWalk.Fold f,double t){
        var q=WallWalk.foldPose(f,t,NORMAL_GAP);
        var feet=new Vec3(q.x()-q.ux(),q.y()-q.uy(),q.z()-q.uz());
        if(t<.12)feet=a.p().lerp(feet,t/.12);
        var n=new Vec3(q.nx(),q.ny(),q.nz());
        return new Draw(feet,a.normal().toYRot(),(float)-Math.toDegrees(Math.asin(q.ny())),n);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void player(RenderPlayerEvent.Pre e){
        if(!LAB||e.isCanceled()||owner==null)return;
        var m=Minecraft.getInstance();var target=e.getEntity();
        if(world!=m.level||owner!=m.player){owner=null;anchor=null;return;}
        if(target!=owner||target.isInvisible()||target.isSpectator())return;
        var p=e.getPoseStack();p.pushPose();
        try{
            float a=Mth.rotLerp(e.getPartialTick(),target.yBodyRotO,target.yBodyRot);
            var center=target.getPosition(e.getPartialTick());
            var plane=center;float pitch=0;Vec3 normal=null;
            if(anchor!=null){
                var drawn=draw(anchor);plane=drawn.p();
                if(plane.distanceToSqr(center)>20.0){anchor=null;motion=null;turn=null;landed=null;return;}
                var diff=plane.subtract(center);p.translate(diff.x,diff.y,diff.z);
                a=drawn.yaw();pitch=drawn.pitch();normal=drawn.normal();
            }
            p.mulPose(Axis.YP.rotationDegrees(-a));
            if(pitch!=0)p.mulPose(Axis.XP.rotationDegrees(pitch));
            var skin=m.player.getSkin();
            boolean slim=skin.model()==PlayerSkin.Model.SLIM;
            var v=e.getMultiBufferSource().getBuffer(RenderType.entityCutout(skin.texture()));
            for(var q:PaperSkin.layoutFor(slim)){
                if(q.wear()>=0&&!target.isModelPartShown(WEAR[q.wear()]))continue;
                emit(p.last(),v,q,true,e.getPackedLight());
                if(anchor==null)emit(p.last(),v,q,false,e.getPackedLight());
            }
            var eye=m.gameRenderer.getMainCamera().getPosition().subtract(plane);
            double d=eye.dot(normal==null?Vec3.directionFromRotation(0,a):normal);
            if(d>.1&&!frontSeen){frontSeen=true;LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER drawn front slim={} anchored={}",slim,anchor!=null);}
            if(d<-.1&&!backSeen){backSeen=true;LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER drawn back slim={} anchored={}",slim,anchor!=null);}
            e.setCanceled(true);
        }finally{p.popPose();}
    }
    private static void emit(PoseStack.Pose p,VertexConsumer b,PaperSkin.Panel q,boolean front,int light){
        var s=front?q.front():q.back();
        float x1=q.x()/16,x2=(q.x()+q.w())/16,y1=q.y()/16,y2=(q.y()+q.h())/16;
        float u1=s.u()/64f,u2=(s.u()+s.w())/64f,v1=s.v()/64f,v2=(s.v()+s.h())/64f;
        float n=front?1:-1,z=q.wear()<0?0:n*PaperSkin.OVERLAY;
        if(front){
            put(p,b,x1,y1,z,u1,v2,light,n);put(p,b,x2,y1,z,u2,v2,light,n);
            put(p,b,x2,y2,z,u2,v1,light,n);put(p,b,x1,y2,z,u1,v1,light,n);
        }else{
            put(p,b,x2,y1,z,u1,v2,light,n);put(p,b,x1,y1,z,u2,v2,light,n);
            put(p,b,x1,y2,z,u2,v1,light,n);put(p,b,x2,y2,z,u1,v1,light,n);
        }
    }
    private static void put(PoseStack.Pose p,VertexConsumer b,float x,float y,float z,float u,float v,int light,float n){
        b.addVertex(p,x,y,z).setColor(255,255,255,255).setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p,0,0,n);
    }
    private PaperPreview(){}
}

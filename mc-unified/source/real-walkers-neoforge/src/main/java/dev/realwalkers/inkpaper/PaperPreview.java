package dev.realwalkers.inkpaper;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;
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
import net.neoforged.neoforge.client.event.ClientTickEvent;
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
    private static SideTurn sideTurn;
    private static WallWalk.Face lyingSide;
    private record SideTurn(WallWalk.Face face,boolean returning,long began) {}
    private static final PaperCamera<CameraType> VIEW=new PaperCamera<>(CameraType.THIRD_PERSON_BACK);
    private static boolean followPlayer,shadowSeen;
    private static final PaperGait GAIT=new PaperGait();
    private static final long MORPH_NANOS=380_000_000L;
    private static final DustParticleOptions INK=new DustParticleOptions(new Vector3f(.31f,.54f,.62f),.57f);
    private static long joining;
    private static Leaving leaving;
    private static PoseStack morphStack;
    private record Leaving(Object player,Object level,Anchor from,long began) {}

    private static int lastWalkX,lastWalkY,lastWalkZ;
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
        root.then(Commands.literal("flat").executes(c->enable(false,false,c.getSource())));
        root.then(Commands.literal("wall").executes(c->enable(true,false,c.getSource())));
        root.then(Commands.literal("walk").executes(c->enable(true,true,c.getSource())));
        for(var action:new String[]{"up","down","left","right"})
            root.then(Commands.literal(action).executes(c->advance(action,c.getSource())));
        root.then(Commands.literal("off").executes(c->{
            beginExit(Minecraft.getInstance());
            c.getSource().sendSuccess(()->Component.literal("已恢复立体"),false);return 1;
        }));
        e.getDispatcher().register(root);
    }
    private static int enable(boolean attach,boolean walk,net.minecraft.commands.CommandSourceStack source){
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
            if(walk){
                double d=(player.getX()-px)*side.getStepX()+(player.getZ()-pz)*side.getStepZ();
                if(d<.27||d>.56||!validWallAt(m,foot,side)){
                    source.sendFailure(Component.literal("请先走到墙边，贴面预览不改变角色碰撞"));return 0;
                }
            }
            wall=new Anchor(side,new Vec3(px+side.getStepX()*NORMAL_GAP,player.getY(),pz+side.getStepZ()*NORMAL_GAP),new WallWalk.Anchor(foot,facing));
        }
        if(leaving!=null||(owner!=null&&(owner!=player||world!=m.level)))reset(m);
        var before=m.options.getCameraType();
        applyCamera(m,attach);
        frontSeen=backSeen=false;owner=player;world=m.level;anchor=wall;motion=null;turn=null;landed=null;sideTurn=null;lyingSide=null;
        followPlayer=walk;shadowSeen=false;GAIT.reset();
        joining=attach?System.nanoTime():0L;
        if(attach)inkBurst(m,wall);
        if(walk){lastWalkX=wall.surface().wall().x();lastWalkY=wall.surface().wall().y();lastWalkZ=wall.surface().wall().z();}
        LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER camera entry {}->{} attached={} follow={}",before,m.options.getCameraType(),attach,walk);
        source.sendSuccess(()->Component.literal(attach?"双面纸片：墙面对齐预览":"双面纸片：立体渲染已替换"),false);
        return 1;
    }
    private static void applyCamera(Minecraft m,boolean attached){
        var next=attached?VIEW.enter(m.options.getCameraType()):VIEW.leave();
        if(next!=null){
            var old=m.options.getCameraType();
            m.options.setCameraType(next);
            if(old.isFirstPerson()!=next.isFirstPerson())
                m.gameRenderer.checkEntityPostEffect(next.isFirstPerson()?m.getCameraEntity():null);
            m.levelRenderer.needsUpdate();
            if(!attached)LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER camera restored {}->{}",old,next);
        }
    }
    private static void reset(Minecraft m){
        leaving=null;joining=0;
        applyCamera(m,false);
        owner=null;world=null;anchor=null;motion=null;turn=null;landed=null;sideTurn=null;lyingSide=null;followPlayer=false;GAIT.reset();
    }
    private static void beginExit(Minecraft m){
        if(leaving!=null)return;
        if(anchor==null||landed!=null||turn!=null||sideTurn!=null||lyingSide!=null||m.player!=owner||m.level!=world){
            reset(m);return;
        }
        var old=anchor;
        inkBurst(m,old);
        leaving=new Leaving(owner,world,old,System.nanoTime());joining=0;
        anchor=null;motion=null;followPlayer=false;GAIT.reset();
        LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER leave morph started");
    }
    private static void inkBurst(Minecraft m,Anchor a){
        if(m.level==null)return;
        var n=a.normal();
        var point=a.p();
        var r=m.level.random;
        for(int i=0;i<8;i++){
            double side=(r.nextDouble()-.5)*.85;
            double hop=(r.nextDouble()-.45)*.015;
            m.level.addParticle(INK,point.x+side*n.getStepZ()+n.getStepX()*.026,
                point.y+.18+r.nextDouble()*1.55,point.z-side*n.getStepX()+n.getStepZ()*.026,
                n.getStepX()*.012,hop,n.getStepZ()*.012);
        }
    }
    private static double easeMorph(double t){t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    private static void morph3d(PoseStack p,Anchor face,Vec3 body,double progress){
        double amount=easeMorph(progress),depth=Math.max(.035,1-amount);
        var shift=face.p().subtract(body).scale(amount);
        p.pushPose();
        p.translate(shift.x,shift.y,shift.z);
        p.scale(face.normal().getStepX()==0?1:(float)depth,1,face.normal().getStepZ()==0?1:(float)depth);
        morphStack=p;
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void playerPost(RenderPlayerEvent.Post e){
        if(morphStack!=null&&e.getPoseStack()==morphStack){
            morphStack.popPose();morphStack=null;
        }
    }

    private static boolean validWallAt(Minecraft m,WallWalk.Cell cell,Direction side){
        var level=m.level;
        var foot=new net.minecraft.core.BlockPos(cell.x(),cell.y(),cell.z());
        var head=foot.above();var airFoot=foot.relative(side);var airHead=head.relative(side);
        return level.hasChunkAt(foot)&&level.hasChunkAt(head)&&level.hasChunkAt(airFoot)&&level.hasChunkAt(airHead)
            &&level.getBlockState(foot).isFaceSturdy(level,foot,side)&&level.getBlockState(head).isFaceSturdy(level,head,side)
            &&level.getBlockState(airFoot).getCollisionShape(level,airFoot).isEmpty()
            &&level.getBlockState(airHead).getCollisionShape(level,airHead).isEmpty();
    }
    @SubscribeEvent public static void clientTick(ClientTickEvent.Post e){
        if(!LAB||owner==null)return;
        var m=Minecraft.getInstance();var player=m.player;
        if(world!=m.level||owner!=player||player.isDeadOrDying()||player.isSpectator()){reset(m);return;}
        if(leaving!=null){
            if(System.nanoTime()-leaving.began()>=MORPH_NANOS)reset(m);
            return;
        }
        if(!followPlayer||anchor==null)return;
        var side=anchor.normal();var fixed=anchor.p();
        double spacing=(player.getX()-fixed.x)*side.getStepX()+(player.getZ()-fixed.z)*side.getStepZ()+NORMAL_GAP;
        var prev=anchor.surface();
        var now=new WallWalk.Cell(side.getStepX()==0?Mth.floor(player.getX()):prev.wall().x(),
            Mth.floor(player.getY()),side.getStepZ()==0?Mth.floor(player.getZ()):prev.wall().z());
        if(spacing<.23||spacing>.59||!validWallAt(m,now,side)){beginExit(m);return;}
        if(now.x()!=lastWalkX||now.y()!=lastWalkY||now.z()!=lastWalkZ){
            LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER vanilla follow cell={} bodyY={} dy={} onGround={}",now,player.getY(),player.getDeltaMovement().y,player.onGround());
            lastWalkX=now.x();lastWalkY=now.y();lastWalkZ=now.z();
        }
        double sideTravel=(player.getX()-fixed.x)*side.getStepZ()-(player.getZ()-fixed.z)*side.getStepX();
        if(player.onGround())GAIT.step(sideTravel); else GAIT.reset();
        anchor=new Anchor(side,new Vec3(side.getStepX()==0?player.getX():fixed.x,player.getY(),
            side.getStepZ()==0?player.getZ():fixed.z),new WallWalk.Anchor(now,prev.normal()));
    }

    public static boolean hidesVanillaShadow(net.minecraft.world.entity.Entity actor){
        if(!LAB||actor==null||actor!=owner)return false;
        var m=Minecraft.getInstance();
        if(owner!=m.player||world!=m.level||m.options.getCameraType().isFirstPerson())return false;
        if(!shadowSeen){
            shadowSeen=true;
            LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER original entity shadow suppressed");
        }
        return true;
    }

    private static int advance(String action,net.minecraft.commands.CommandSourceStack source){
        var m=Minecraft.getInstance();
        if(followPlayer||leaving!=null||anchor==null||m.level==null||owner!=m.player||world!=m.level)return 0;
        if(motion!=null||turn!=null||sideTurn!=null)return 0;
        var level=m.level;
        var cells=new WallWalk.World(){
            net.minecraft.core.BlockPos pos(WallWalk.Cell c){return new net.minecraft.core.BlockPos(c.x(),c.y(),c.z());}
            public boolean loaded(WallWalk.Cell c){return level.hasChunkAt(pos(c));}
            public boolean supports(WallWalk.Cell c,WallWalk.Face f){
                var p=pos(c);return level.getBlockState(p).isFaceSturdy(level,p,Direction.valueOf(f.name()));
            }
            public boolean air(WallWalk.Cell c){return level.getBlockState(pos(c)).getCollisionShape(level,pos(c)).isEmpty();}
        };
        if(landed!=null&&(action.equals("left")||action.equals("right"))){
            int side=action.equals("left")?1:-1;
            if(lyingSide!=null){
                if(landed.wall().tangent(-side)!=lyingSide)return 0;
                if(WallWalk.horizontalSide(cells,landed,-side)!=lyingSide)return 0;
                sideTurn=new SideTurn(lyingSide,true,System.nanoTime());
            }else{
                var face=WallWalk.horizontalSide(cells,landed,side);
                if(face==null){source.sendFailure(Component.literal("侧面不连续或被堵，纸片停下"));return 0;}
                sideTurn=new SideTurn(face,false,System.nanoTime());
                LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER horizontal corner {}->{} horizontal-body=true",landed.floor(),face);
            }
            return 1;
        }
        if(lyingSide!=null)return 0;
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

    private static PaperCrease.Map currentCrease(){
        if(sideTurn!=null){
            var step=sideTurn;
            double t=Math.min(1,(System.nanoTime()-step.began())/720_000_000.);
            if(t>=1){
                lyingSide=step.returning()?null:step.face();sideTurn=null;
                LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER horizontal corner end normal={} horizontal-body=true",
                    lyingSide==null?landed.floor():lyingSide);
            }
            return PaperCrease.horizontalSide(landed,step.face(),step.returning()?1-t:t,NORMAL_GAP);
        }
        if(lyingSide!=null)return PaperCrease.horizontalSide(landed,lyingSide,1,NORMAL_GAP);
        if(turn!=null){
            var f=turn;
            double t=Math.min(1,(System.nanoTime()-f.began())/760_000_000.);
            return PaperCrease.vertical(f.fold(),f.returning()?1-t:t,NORMAL_GAP);
        }
        if(landed!=null)return PaperCrease.vertical(landed,1,NORMAL_GAP);
        if(motion!=null&&motion.change()==WallWalk.Change.OUTER_CORNER){
            var t=motion;double q=Math.min(1,(System.nanoTime()-t.began())/700_000_000.);
            return PaperCrease.lateral(t.before().surface(),t.after().surface(),t.before().p().y,q,NORMAL_GAP);
        }
        return null;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void player(RenderPlayerEvent.Pre e){
        if(!LAB||e.isCanceled()||owner==null)return;
        var m=Minecraft.getInstance();var target=e.getEntity();
        if(world!=m.level||owner!=m.player)return;
        if(target!=owner||target.isInvisible()||target.isSpectator())return;
        var p=e.getPoseStack();
        var body=target.getPosition(e.getPartialTick());
        if(leaving!=null&&leaving.player()==target&&leaving.level()==m.level){
            double q=(System.nanoTime()-leaving.began())/(double)MORPH_NANOS;
            if(q<1)morph3d(p,leaving.from(),body,1-q);
            return;
        }
        if(joining!=0&&anchor!=null){
            double q=(System.nanoTime()-joining)/(double)MORPH_NANOS;
            if(q<1){morph3d(p,anchor,body,q);return;}
            joining=0;
            LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER enter morph completed");
        }
        p.pushPose();
        try{
            float a=Mth.rotLerp(e.getPartialTick(),target.yBodyRotO,target.yBodyRot);
            var center=target.getPosition(e.getPartialTick());
            var plane=center;float pitch=0;Vec3 normal=null;
            var crease=currentCrease();
            var skin=m.player.getSkin();
            boolean slim=skin.model()==PlayerSkin.Model.SLIM;
            if(crease!=null){
                if(anchor.p().distanceToSqr(center)>25.0){reset(m);return;}
                draw(anchor); // advance the preview state; draw only the two contact faces
                var v=e.getMultiBufferSource().getBuffer(RenderType.entityCutout(skin.texture()));
                for(var q:PaperSkin.layoutFor(slim)){
                    if(q.wear()>=0&&!target.isModelPartShown(WEAR[q.wear()]))continue;
                    emitCrease(p.last(),v,q,crease,center,e.getPackedLight());
                }
                e.setCanceled(true);
                return;
            }
            if(anchor!=null){
                var drawn=draw(anchor);plane=drawn.p();
                if(followPlayer)plane=new Vec3(anchor.normal().getStepX()==0?center.x:plane.x,center.y,
                    anchor.normal().getStepZ()==0?center.z:plane.z);
                if(plane.distanceToSqr(center)>20.0){reset(m);return;}
                var diff=plane.subtract(center);p.translate(diff.x,diff.y,diff.z);
                a=drawn.yaw();pitch=drawn.pitch();normal=drawn.normal();
            }
            p.mulPose(Axis.YP.rotationDegrees(-a));
            if(pitch!=0)p.mulPose(Axis.XP.rotationDegrees(pitch));
            var v=e.getMultiBufferSource().getBuffer(RenderType.entityCutout(skin.texture()));
            for(var q:PaperSkin.layoutFor(slim)){
                if(q.wear()>=0&&!target.isModelPartShown(WEAR[q.wear()]))continue;
                if(followPlayer&&q.y()==0){
                    var leg=GAIT.leg(q.x()>=0);
                    p.pushPose();p.translate(leg.x(),leg.y(),0);
                    emit(p.last(),v,q,true,e.getPackedLight());
                    p.popPose();
                }else{
                    emit(p.last(),v,q,true,e.getPackedLight());
                    if(anchor==null)emit(p.last(),v,q,false,e.getPackedLight());
                }
            }
            var eye=m.gameRenderer.getMainCamera().getPosition().subtract(plane);
            double d=eye.dot(normal==null?Vec3.directionFromRotation(0,a):normal);
            if(d>.1&&!frontSeen){frontSeen=true;LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER drawn front slim={} anchored={}",slim,anchor!=null);}
            if(d<-.1&&!backSeen){backSeen=true;LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER drawn back slim={} anchored={}",slim,anchor!=null);}
            e.setCanceled(true);
        }finally{p.popPose();}
    }
    private static void emitCrease(PoseStack.Pose p,VertexConsumer v,PaperSkin.Panel q,PaperCrease.Map m,Vec3 origin,int light){
        double x1=q.x()/16,x2=(q.x()+q.w())/16,y1=q.y()/16,y2=(q.y()+q.h())/16;
        double cut=m.split();
        if(m.vertical()&&cut>y1&&cut<y2){
            emitSegment(p,v,q,m,origin,x1,x2,y1,cut,light);emitSegment(p,v,q,m,origin,x1,x2,cut,y2,light);
        }else if(!m.vertical()&&cut>x1&&cut<x2){
            emitSegment(p,v,q,m,origin,x1,cut,y1,y2,light);emitSegment(p,v,q,m,origin,cut,x2,y1,y2,light);
        }else emitSegment(p,v,q,m,origin,x1,x2,y1,y2,light);
    }
    private static void emitSegment(PoseStack.Pose p,VertexConsumer v,PaperSkin.Panel q,PaperCrease.Map m,Vec3 o,
                                    double x1,double x2,double y1,double y2,int light){
        boolean first=m.before((x1+x2)/2,(y1+y2)/2);
        putSegment(p,v,q,m,o,first,x1,y1,light);putSegment(p,v,q,m,o,first,x2,y1,light);
        putSegment(p,v,q,m,o,first,x2,y2,light);putSegment(p,v,q,m,o,first,x1,y2,light);
    }
    private static void putSegment(PoseStack.Pose p,VertexConsumer v,PaperSkin.Panel q,PaperCrease.Map m,Vec3 o,
                                   boolean first,double x,double y,int light){
        var atlas=q.front();
        var w=m.point(x,y,first,q.wear()<0?0:PaperSkin.OVERLAY);
        var n=first?m.oldNormal():m.newNormal();
        float u=(float)((atlas.u()+atlas.w()*(16*x-q.x())/q.w())/64);
        float vy=(float)((atlas.v()+atlas.h()*(1-(16*y-q.y())/q.h()))/64);
        v.addVertex(p,(float)(w.x()-o.x),(float)(w.y()-o.y),(float)(w.z()-o.z)).setColor(255,255,255,255)
            .setUv(u,vy).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
            .setNormal(p,(float)n.x(),(float)n.y(),(float)n.z());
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

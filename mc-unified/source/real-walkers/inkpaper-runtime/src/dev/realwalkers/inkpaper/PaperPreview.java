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
    private record Anchor(Direction normal, Vec3 p) {}

    @SubscribeEvent public static void commands(RegisterClientCommandsEvent e){
        if(!LAB)return;
        var root=Commands.literal("inkpaper");
        root.then(Commands.literal("flat").executes(c->enable(false,c.getSource())));
        root.then(Commands.literal("wall").executes(c->enable(true,c.getSource())));
        root.then(Commands.literal("off").executes(c->{
            owner=null;world=null;anchor=null;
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
            wall=new Anchor(side,new Vec3(px+side.getStepX()*.005,player.getY(),pz+side.getStepZ()*.005));
        }
        frontSeen=backSeen=false;owner=player;world=m.level;anchor=wall;
        source.sendSuccess(()->Component.literal(attach?"双面纸片：墙面对齐预览":"双面纸片：立体渲染已替换"),false);
        return 1;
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
            var plane=center;
            if(anchor!=null){
                plane=anchor.p();
                if(plane.distanceToSqr(center)>5.0){anchor=null;return;}
                var diff=plane.subtract(center);p.translate(diff.x,diff.y,diff.z);
                a=anchor.normal().toYRot();
            }
            p.mulPose(Axis.YP.rotationDegrees(-a));
            var skin=m.player.getSkin();
            boolean slim=skin.model()==PlayerSkin.Model.SLIM;
            var v=e.getMultiBufferSource().getBuffer(RenderType.entityCutout(skin.texture()));
            for(var q:PaperSkin.layoutFor(slim)){
                if(q.wear()>=0&&!target.isModelPartShown(WEAR[q.wear()]))continue;
                emit(p.last(),v,q,true,e.getPackedLight());
                emit(p.last(),v,q,false,e.getPackedLight());
            }
            var eye=m.gameRenderer.getMainCamera().getPosition().subtract(plane);
            double d=eye.dot(Vec3.directionFromRotation(0,a));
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

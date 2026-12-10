package dev.realwalkers.aquaticorchestra.piano;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="aquaticorchestra",value=Dist.CLIENT)
public final class PianoClient {
    private static int session=-1;
    private static int struck=-1;private static long struckAt;
    private static final boolean[] keyPress=new boolean[2];
    private static long seen;
    private static boolean left,right,releasedOpen;
    private static PianoChart.Nets nets=new PianoChart.Nets();
    private PianoClient(){}
    private static boolean ready(Minecraft m){return m.player!=null&&m.level!=null&&
        PianoPackets.clientStage!=null&&m.screen==null;}
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(!ready(m)||e.getButton()>1||e.getButton()<0)return;
        var stage=PianoPackets.clientStage;
        e.setCanceled(true);
        if(e.getButton()==1&&e.getAction()==GLFW.GLFW_PRESS&&m.player.isShiftKeyDown()){
            PacketDistributor.sendToServer(new PianoPackets.Aim(stage.nonce(),6400,4));
            left=right=false;PianoPackets.clientStage=null;return;
        }
        int button=e.getButton(); boolean press=e.getAction()==GLFW.GLFW_PRESS;
        if(!press){
            if(keyPress[button]){keyPress[button]=false;return;}
            if(button==0)left=false;else {releasedOpen=true;right=false;}
            return;
        }
        if(button==1&&!releasedOpen)return;
        if(stage.free()||stage.kind()==0){
            float yaw=Mth.wrapDegrees(m.player.getYRot()), pitch=m.player.getXRot();
            int n=PianoKeys.pick(m.player,stage.yaw()/100f,yaw,pitch);
            if(n>=0){
                keyPress[button]=true;struck=n;struckAt=m.level.getGameTime();
                PacketDistributor.sendToServer(new PianoPackets.Key(stage.nonce(),n,Math.round(yaw*100),Math.round(pitch*100)));
                return;
            }
        }
        if(!stage.free()) {if(button==0)left=true;else right=true;}
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        var m=Minecraft.getInstance();var s=PianoPackets.clientStage;
        if(m.level==null||m.getConnection()==null){PianoPackets.clientStage=null;session=-1;return;}
        if(s==null){session=-1;left=right=false;return;}
        if(!s.free()&&m.level.getGameTime()-s.at()>PianoChart.END+20){PianoPackets.clientStage=null;return;}
        if(session!=s.nonce()){
            session=s.nonce();nets=new PianoChart.Nets();seen=m.level.getGameTime();
            left=right=false;releasedOpen=false;struck=-1;keyPress[0]=keyPress[1]=false;
        }
        var win=m.getWindow().getWindow();
        // Mouse events are consumed during the chart; clear vanilla's repeatable key state.
        m.options.keyUse.setDown(false);m.options.keyAttack.setDown(false);
        if(m.screen!=null||GLFW.glfwGetMouseButton(win,0)!=GLFW.GLFW_PRESS)left=false;
        if(m.screen!=null||GLFW.glfwGetMouseButton(win,1)!=GLFW.GLFW_PRESS){right=false;releasedOpen=true;}
        if(s.free())return;
        double angle=Mth.wrapDegrees(m.player.getYRot()-s.yaw()/100f);
        double aim=PianoChart.clamp(PianoChart.MIN+(angle+79)*(PianoChart.MAX-PianoChart.MIN)/158,PianoChart.MIN,PianoChart.MAX);
        nets.step(aim,left,right);
        PacketDistributor.sendToServer(new PianoPackets.Aim(s.nonce(),(int)Math.round(aim*100),(left?1:0)|(right?2:0)));
    }
    private static double x(double midi){return -2.42*Math.sin(Math.toRadians(a(midi)));}
    private static double z(double midi){return .44+2.34*Math.cos(Math.toRadians(a(midi)));}
    private static double a(double midi){return -79+158*(midi-PianoChart.MIN)/(PianoChart.MAX-PianoChart.MIN);}
    private static final float TOP=2.94f,NET=1.56f;
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var m=Minecraft.getInstance();var s=PianoPackets.clientStage;
        if(s==null||m.player==null||m.level==null)return;
        float dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        double age=Math.max(0,m.level.getGameTime()-s.at()+dt);
        var eye=e.getCamera().getPosition();
        PoseStack p=new PoseStack();p.translate(-eye.x,-eye.y,-eye.z);
        var body=m.player.getPosition(dt);
        p.translate(body.x,body.y,body.z);
        p.mulPose(Axis.YP.rotationDegrees(-s.yaw()/100f));
        var buf=m.renderBuffers().bufferSource();
        var v=buf.getBuffer(RenderType.debugQuads());
        if(!s.free()){
        // Porous dark sea crest occupies real world-space, behind the note lanes.
        for(int n:PianoChartRange.VALUES){
            double envelope=Math.sin(Math.PI*(n+0.5-PianoChart.MIN)/(PianoChart.MAX-PianoChart.MIN+1));
            double crest=TOP-.06+.095*Math.sin(n*.28);
            if(n%5==0&&envelope>.36)
                ribbon(p,v,n-.31*envelope,n+.12*envelope,crest-.018,crest+.015,0x80b3be,.107);
            for(int j=1;j<5;j++){
                if(Math.floorMod(n*17+j*11,11+j*3)>1+(j==2?1:0))continue;
                double depth=.47*envelope,c=(j==2?.20:.12)*envelope;
                double height=crest-depth*j/5;
                int color=j==2?0x42627b:0x4e7188;
                ribbon(p,v,n-c,n+c,height-.033*envelope,height,color,.11);
            }
        }
        for(int n=PianoChart.MIN;n<PianoChart.MAX;n++){
            ribbon(p,v,n,n+1,NET-.015,NET+.013,0x3f6879,0);
            if(n%5==0)ribbon(p,v,n-.25,n+.15,TOP-.009,TOP+.009,0x789ead,0);
        }
        span(p,v,nets.left,(left||nets.glideL)?0x86f3d9:0x5eafab);
        span(p,v,nets.right,(right||nets.glideR)?0xffb6d3:0xb57a9d);
        for(var cue:PianoChart.SCORE){
            double ahead=cue.tick()-age;
            if(ahead<0||ahead>PianoChart.LEAD)continue;
            double y=NET+(TOP-NET)*ahead/PianoChart.LEAD;
            for(int i=0;i<cue.notes().length;i++){
                int n=cue.notes()[i];double xx=x(n), zz=z(n);
                int species=cue.duration().fishIndex();
                var swims=PianoFish.MESHES.get(species);
                var mesh=swims.get(Math.floorMod((int)(age*0.7)+n+i,swims.size()));
                p.pushPose();
                p.translate(xx,y,zz);
                p.mulPose(Axis.YP.rotationDegrees((float)-a(n)));
                // Source uses Minecraft model up as tail direction; position +Y=0
                // is the approved fish nose. Wiggling frames leave this pivot fixed.
                float length=cue.duration().fishLength();
                p.scale(PianoChart.FISH_WIDTH,length,PianoChart.FISH_DEPTH);
                for(var b:mesh)faces(p,v,b.x(),b.y(),b.z(),b.X(),b.Y(),b.Z(),b.color(),b.mask());
                p.popPose();
                if(i>0){
                    double prev=cue.notes()[i-1];
                    ribbon(p,v,prev,n,y+length*.35,y+length*.35+.011,0xc6a37f,-.013);
                }
            }
        }
        }
        if(s.kind()==0||s.free()){
            int hovered=PianoKeys.pick(m.player,s.yaw()/100f,m.player.getYRot(),m.player.getXRot());
            boolean grand=s.kind()==0;
            // Full common 88-note surface; for the compact electronic instrument
            // this is a floating practice layer, not a larger held model.
            if(grand){
                for(var part:GrandCase.PARTS)
                    faces(p,v,part.x(),part.y(),part.z(),part.X(),part.Y(),part.Z(),part.rgb(),part.faces());
            }else{
                cuboid(p,v,-.98,.84,.94,.98,.98,1.24,0x214452);
                cuboid(p,v,-.98,.96,1.18,.98,1.04,1.24,0x527f83);
            }
            for(var k:PianoKeys.KEYS){
                var b=k.bounds();
                boolean down=(k.midi()==struck&&m.level.getGameTime()-struckAt<5);
                int c=k.black()?(down?0x66b0a5:k.midi()==hovered?0x53857e:0x29384a):
                    (down?0x82d6c7:k.midi()==hovered?0xcde9cf:(grand&&k.midi()%2==0?0xe6d7bb:0xf1e6cb));
                double dy=down?.008:0;
                cuboid(p,v,b.minX,b.minY-dy,b.minZ,b.maxX,b.maxY-dy,b.maxZ,c);
            }
        }
        buf.endBatch(RenderType.debugQuads());
        if(s.free())return;
        if(!s.free()){
            var line=buf.getBuffer(RenderType.lines());
            // Decorative trajectories continue above a normal forward frame.
            // Fish still spawn at TOP, so height/timing of the playable cues are unchanged.
            final float fadeStart=4.68f, end=5.72f;
            for(int midi=PianoChart.MIN;midi<=PianoChart.MAX;midi++){
                float px=(float)x(midi),pz=(float)z(midi);
                int opacity=PianoChart.natural(midi)?71:37;
                guide(line,p,px,NET,pz,opacity);
                guide(line,p,px,fadeStart,pz,opacity);
                guide(line,p,px,fadeStart,pz,opacity);
                guide(line,p,px,end,pz,0);
            }
            buf.endBatch(RenderType.lines());
        }
    }
    private static void guide(VertexConsumer v,PoseStack p,float x,float y,float z,int alpha){
        v.addVertex(p.last(),x,y,z).setColor(89,148,162,alpha).setNormal(p.last(),0f,1f,0f);
    }
    private static void span(PoseStack p,VertexConsumer v,double from,int hue){
        double a=PianoChart.pitch(from-.5),b=PianoChart.pitch(from+PianoChart.WIDTH-.5);
        for(double n=a;n<b;n+=.5){
            ribbon(p,v,n,Math.min(n+.5,b),NET-.025,NET+.015,hue,-.016);
            ribbon(p,v,n,Math.min(n+.5,b),NET+.119,NET+.145,hue,-.016);
            ribbon(p,v,n,Math.min(n+.07,b),NET+.02,NET+.127,hue,-.016);
        }
        for(double n:new double[]{a,b})ribbon(p,v,n,n+.14,NET-.005,NET+.156,hue,-.016);
    }
    private static void ribbon(PoseStack p,VertexConsumer v,double i,double j,double l,double h,int c,double offset){
        double a=x(i), b=x(j), y=z(i)+offset, z=z(j)+offset;
        quad(p,v,c,a,l,y,b,l,z,b,h,z,a,h,y);quad(p,v,c,a,h,y,b,h,z,b,l,z,a,l,y);
    }
    private static void quad(PoseStack p,VertexConsumer v,int c,double... points){
        for(int i=0;i<12;i+=3)v.addVertex(p.last(),(float)points[i],(float)points[i+1],(float)points[i+2])
            .setColor(c>>16&255,c>>8&255,c&255,255);
    }
    private static void cuboid(PoseStack p,VertexConsumer v,double a,double b,double c,double d,double e,double f,int color){
        faces(p,v,a,b,c,d,e,f,color,63);
    }
    private static void faces(PoseStack p,VertexConsumer v,double a,double b,double c,double d,double e,double f,int color,int mask){
        if((mask&1)!=0)quad(p,v,color,a,b,c,a,e,c,d,e,c,d,b,c);
        if((mask&2)!=0)quad(p,v,color,d,b,f,d,e,f,a,e,f,a,b,f);
        if((mask&4)!=0)quad(p,v,color,a,b,f,a,e,f,a,e,c,a,b,c);
        if((mask&8)!=0)quad(p,v,color,d,b,c,d,e,c,d,e,f,d,b,f);
        if((mask&16)!=0)quad(p,v,color,a,e,c,a,e,f,d,e,f,d,e,c);
        if((mask&32)!=0)quad(p,v,color,a,b,f,a,b,c,d,b,c,d,b,f);
    }

    private static final class PianoChartRange {
        static final int[] VALUES=java.util.stream.IntStream.rangeClosed(PianoChart.MIN,PianoChart.MAX).toArray();
    }
}

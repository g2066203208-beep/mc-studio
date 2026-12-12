package dev.realwalkers.aquaticorchestra.guitar;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.realwalkers.aquaticorchestra.piano.PianoChart;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** World-space guitar show. Rotation aim alone catches timed fish. F8 toggles the separate reference TAB. */
@EventBusSubscriber(modid="aquaticorchestra",value=Dist.CLIENT)
public final class GuitarClient {
    private static final double EYE=1.62,CATCH_X=.86,CATCH_Z=2.58;
    private static final int[] RAIL={0x83bdac,0xa1c7cc,0x97b5d8,0xd2b688,0xca9eaa};
    private static final String TAB_TITLE="TIDEGLASS  /  Guitar TAB   4/4   96 BPM";
    private static final boolean TRACE=Boolean.getBoolean("realwalkers.aquatic.guitarTrace");
    private static int session=-1,lastLane=-1;
    private static boolean tab=false;
    private GuitarClient(){}

    /** A ray intersects a physical catch plane; no click is involved. */
    private static Vec3 project(double yaw,double pitch){
        Vec3 d=Vec3.directionFromRotation((float)pitch,(float)yaw);
        if(d.z<.08)return null;
        double depth=CATCH_Z/d.z;
        return new Vec3(d.x*depth,EYE+d.y*depth,CATCH_Z);
    }
    private static int aimLane(Vec3 a){
        if(a==null||Math.abs(a.x-CATCH_X)>.205)return 0;
        int h=(int)Math.round((a.y-height(1))/.204);
        return h>=0&&h<5&&Math.abs(a.y-height(h+1))<.086?h+1:0;
    }
    @SubscribeEvent public static void key(InputEvent.Key e){
        if(e.getKey()!=GLFW.GLFW_KEY_F8||e.getAction()!=GLFW.GLFW_PRESS)return;
        var m=Minecraft.getInstance();
        if(GuitarPackets.clientStage!=null&&m.player!=null&&m.screen==null)tab=!tab;
    }
    private static String missingSample(Minecraft m,int kind){
        var resources=m.getResourceManager();
        for(var cue:GuitarChart.score(kind))for(var note:cue.notes()){
            int length=cue.shortNote()?1:0;
            var event=ResourceLocation.fromNamespaceAndPath("aquaticorchestra","guitarnote."+kind+"."+note.midi()+"."+length);
            var file=ResourceLocation.fromNamespaceAndPath("aquaticorchestra","sounds/guitarnote/"+kind+"/"+note.midi()+"_"+length+".ogg");
            if(m.getSoundManager().getSoundEvent(event)==null||resources.getResource(file).isEmpty())return event.getPath();
        }
        return null;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        var m=Minecraft.getInstance();var s=GuitarPackets.clientStage;
        if(m.player==null||m.level==null||m.getConnection()==null){
            GuitarPackets.clientStage=null;session=-1;tab=false;lastLane=-1;return;
        }
        if(s==null){session=-1;tab=false;lastLane=-1;return;}
        if(session!=s.nonce()){
            session=s.nonce();lastLane=-1;
            var missing=missingSample(m,s.instrument());
            if(missing!=null){
                m.player.displayClientMessage(Component.literal("吉他谱缺少实录音源："+missing),false);
                GuitarPackets.clientStage=null;
                PacketDistributor.sendToServer(new GuitarPackets.Aim(s.nonce(),-1));
                return;
            }
            if(TRACE)com.mojang.logging.LogUtils.getLogger().info("AQUA_GUITAR render session {} intro {} yaw {}",session,s.at(),s.yaw()/100f);
        }
        int lane=m.screen==null?aimLane(project(Mth.wrapDegrees(m.player.getYRot()-s.yaw()/100f),m.player.getXRot())):0;
        if(TRACE&&lane!=lastLane)com.mojang.logging.LogUtils.getLogger().info("AQUA_GUITAR cursor lane {} at {}",lane,m.level.getGameTime()-s.at());
        lastLane=lane;
        PacketDistributor.sendToServer(new GuitarPackets.Aim(s.nonce(),lane));
    }
    private static double height(int lane){return 1.04+(lane-1)*.204;}
    private static Vec3 point(double t,int lane,double clock){
        double arc=Math.sin(t*Math.PI), fade=arc*arc;
        // Positive local X is to the player's left. Y/depth differ through the arc.
        return new Vec3(CATCH_X-1.80*t,
            height(lane)+.038*arc+.009*fade*Math.sin(t*9.0-clock*.132+lane*.25),
            CATCH_Z+.108*arc+t*.075);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var m=Minecraft.getInstance();var s=GuitarPackets.clientStage;
        if(s==null||m.player==null||m.level==null)return;
        var dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var clock=m.level.getGameTime()-s.at()+dt;
        if(clock>GuitarChart.END+12)return;
        var eye=e.getCamera().getPosition();var body=m.player.getPosition(dt);
        var p=new PoseStack();p.translate(body.x-eye.x,body.y-eye.y+m.player.getEyeHeight()-EYE,body.z-eye.z);
        p.mulPose(Axis.YP.rotationDegrees(-s.yaw()/100f));
        var bg=m.renderBuffers().bufferSource();
        var v=bg.getBuffer(RenderType.debugQuads());
        var cursor=m.screen==null?project(Mth.wrapDegrees(m.player.getViewYRot(dt)-s.yaw()/100f),m.player.getViewXRot(dt)):null;
        int selected=aimLane(cursor);
        // Faded, porous ocean crest behind the real five rods. No full-screen GUI layer.
        for(int i=0;i<31;i++){
            double f=i/30., fade=Math.sin(f*Math.PI);
            if(fade<.07)continue;
            var a=point(f,5,clock);
            double creep=.020*Math.sin(i*.63-clock*.1);
            panel(p,v,a.x-.022,a.y+.112+creep,a.x+.021,a.y+.114+creep,a.z+.045,
                  i%5==0?0x7ba2aa:0x476d83,(int)(82*fade));
            if(i%3!=0){
                var b=point(f,1,clock);
                panel(p,v,b.x-.014,b.y-.075-creep,b.x+.018,b.y-.068-creep,b.z+.07,0x4e7489,(int)(79*fade));
            }
        }
        for(int lane=1;lane<=5;lane++){
            var a=point(0,lane,clock);
            for(int i=1;i<=30;i++){
                var b=point(i/30.,lane,clock);
                rod(p,v,a,b,.011,0x254757,205);
                rod(p,v,a.add(0,.006,-.009),b.add(0,.006,-.009),.0055,RAIL[lane-1],239);
                a=b;
            }
            var gate=point(0,lane,clock).add(0,0,-.018);
            ring(p,v,gate,.057,selected==lane?0xe6dfab:0x739baa,selected==lane?255:199);
        }
        var score=GuitarChart.score(s.instrument());
        for(int i=0;i<score.size();i++){
            var cue=score.get(i);
            double ahead=cue.tick()-clock;
            if(ahead<-.4||ahead>GuitarChart.LEAD)continue;
            int lane=cue.lane(),kind=cue.shortNote()?3:2;
            double t=Math.max(0,ahead/GuitarChart.LEAD);
            var q=point(t,lane,clock).add(0,.013,-.009);
            var frames=Fish.STAGES.get(kind%Fish.STAGES.size());
            var fish=frames.get(Math.floorMod((int)(clock*.63)+cue.tick(),frames.size()));
            p.pushPose();p.translate(q.x,q.y,q.z);
            p.mulPose(Axis.ZP.rotationDegrees(90));       // nose toward screen-left
            p.scale(PianoChart.FISH_WIDTH,PianoChart.WHOLE_LENGTH/(cue.shortNote()?8:4),PianoChart.FISH_DEPTH);
            for(var b:fish)faces(p,v,b.x(),b.y(),b.z(),b.X(),b.Y(),b.Z(),b.color(),b.mask(),255);
            p.popPose();
        }
        if(cursor!=null&&cursor.x>-.99&&cursor.x<1.11&&cursor.y>.91&&cursor.y<2.03){
            ring(p,v,cursor.add(0,0,-.026),.033,selected==0?0xc6d9dc:0xffe9a8,248);
        }
        if(tab)panel(p,v,-.93,.10,.93,.834,2.74,0x102a38,238);
        bg.endBatch(RenderType.debugQuads());
        if(tab)renderTab(m,p,bg,clock,s.instrument());
    }

    private static void renderTab(Minecraft m,PoseStack p,MultiBufferSource.BufferSource bg,double clock,int instrument){
        p.pushPose();
        // One physical score below the chart, six strings. It is not a rhythm rail.
        p.translate(.871,.817,2.724);p.scale(-.0056f,-.0056f,.0056f);
        var f=m.font;
        final int c=0xffcce2e0,a=0xffe2bd84;
        String[] labels=instrument==2?new String[]{"G","D","A","E"}:new String[]{"e","B","G","D","A","E"};
        f.drawInBatch(instrument==2?"TIDEGLASS  /  Bass TAB   4/4   96 BPM":TAB_TITLE,1,0,c,false,p.last().pose(),bg,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        for(int j=0;j<labels.length;j++){
            String bar=labels[j]+" |-----------------------------------------------|";
            f.drawInBatch(bar,1,22+j*12,c,false,p.last().pose(),bg,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
            f.drawInBatch("|",158,22+j*12,c,false,p.last().pose(),bg,Font.DisplayMode.NORMAL,0xff102a38,LightTexture.FULL_BRIGHT);
        }
        f.drawInBatch("Am",20,10,a,false,p.last().pose(),bg,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        f.drawInBatch("G",170,10,a,false,p.last().pose(),bg,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        int i=0;
        for(var cue:GuitarChart.score(instrument)){
            int eighth=(int)Math.round((cue.tick()-GuitarChart.FIRST)/6.25);
            float x=23+(eighth/8)*150+(eighth%8)*17;
            int col=Math.abs(cue.tick()-clock)<4?0xffffda93:0xfff0f3e3;
            for(var note:cue.notes()){
                var txt=String.valueOf(note.fret());
                f.drawInBatch(txt,x,22+(note.string()-1)*12,col,false,p.last().pose(),bg,Font.DisplayMode.NORMAL,0xff102a38,LightTexture.FULL_BRIGHT);
            }
            String dur=cue.shortNote()?"♪":"♩";
            f.drawInBatch(dur,x,94,col,false,p.last().pose(),bg,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
            i++;
        }
        f.drawInBatch("♩=quarter  ♪=eighth   |   F8",1,111,c,false,p.last().pose(),bg,Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        p.popPose();
        bg.endBatch();
    }

    private static void ring(PoseStack p,VertexConsumer v,Vec3 c,double r,int color,int alpha){
        for(int i=0;i<16;i++){
            double a=i*Math.PI/8,b=(i+1)*Math.PI/8,w=.004;
            quad(p,v,color,alpha,c.x+(r-w)*Math.cos(a),c.y+(r-w)*Math.sin(a),c.z,
              c.x+(r+w)*Math.cos(a),c.y+(r+w)*Math.sin(a),c.z,
              c.x+(r+w)*Math.cos(b),c.y+(r+w)*Math.sin(b),c.z,
              c.x+(r-w)*Math.cos(b),c.y+(r-w)*Math.sin(b),c.z);
        }
    }
    private static void rod(PoseStack p,VertexConsumer v,Vec3 a,Vec3 b,double w,int c,int alpha){
        quad(p,v,c,alpha,a.x,a.y-w,a.z-w,b.x,b.y-w,b.z-w,b.x,b.y+w,b.z-w,a.x,a.y+w,a.z-w);
        quad(p,v,c,alpha,a.x,a.y+w,a.z-w,b.x,b.y+w,b.z-w,b.x,b.y+w,b.z+w,a.x,a.y+w,a.z+w);
        quad(p,v,c,alpha,a.x,a.y-w,a.z+w,b.x,b.y-w,b.z+w,b.x,b.y-w,b.z-w,a.x,a.y-w,a.z-w);
    }
    private static void panel(PoseStack p,VertexConsumer v,double x,double y,double X,double Y,double z,int c,int alpha){
        quad(p,v,c,alpha,x,y,z,X,y,z,X,Y,z,x,Y,z);
    }
    private static void quad(PoseStack p,VertexConsumer v,int c,int alpha,double... points){
        for(int i=0;i<12;i+=3)v.addVertex(p.last(),(float)points[i],(float)points[i+1],(float)points[i+2])
            .setColor(c>>16&255,c>>8&255,c&255,alpha);
    }
    private static void faces(PoseStack p,VertexConsumer v,double a,double b,double c,double d,double e,double f,int color,int mask,int alpha){
        if((mask&1)!=0)quad(p,v,color,alpha,a,b,c,a,e,c,d,e,c,d,b,c);
        if((mask&2)!=0)quad(p,v,color,alpha,d,b,f,d,e,f,a,e,f,a,b,f);
        if((mask&4)!=0)quad(p,v,color,alpha,a,b,f,a,e,f,a,e,c,a,b,c);
        if((mask&8)!=0)quad(p,v,color,alpha,d,b,c,d,e,c,d,e,f,d,b,f);
        if((mask&16)!=0)quad(p,v,color,alpha,a,e,c,a,e,f,d,e,f,d,e,c);
        if((mask&32)!=0)quad(p,v,color,alpha,a,b,f,a,b,c,d,b,c,d,b,f);
    }

    private static final class Fish{
        private record Box(float x,float y,float z,float X,float Y,float Z,int color,int mask){}
        static final List<List<List<Box>>> STAGES=load();
        private static List<List<List<Box>>> load(){
            var rows=new ArrayList<List<List<Box>>>();
            // The approved voxel archive is shared with the piano; no extra third-party mod.
            try(var raw=GuitarClient.class.getResourceAsStream("/assets/aquaticorchestra/piano/fish-voxels.json")){
                if(raw==null)throw new IllegalStateException("Missing aquatic fish voxel archive");
                var j=JsonParser.parseReader(new InputStreamReader(raw,StandardCharsets.UTF_8)).getAsJsonObject();
                for(var item:j.getAsJsonArray("fish")){
                    var frames=new ArrayList<List<Box>>();
                    for(var frame:item.getAsJsonObject().getAsJsonArray("frames")){
                        var a=new ArrayList<Box>();var s=frame.getAsJsonArray();
                        for(int i=0;i<s.size();i+=8)a.add(new Box(s.get(i).getAsFloat(),s.get(i+1).getAsFloat(),s.get(i+2).getAsFloat(),
                            s.get(i+3).getAsFloat(),s.get(i+4).getAsFloat(),s.get(i+5).getAsFloat(),s.get(i+6).getAsInt(),s.get(i+7).getAsInt()));
                        frames.add(List.copyOf(a));
                    }
                    rows.add(List.copyOf(frames));
                }
            }catch(java.io.IOException e){throw new IllegalStateException("Cannot load aquatic fish voxel archive",e);}
            return List.copyOf(rows);
        }
    }
}

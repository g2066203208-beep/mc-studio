package dev.realwalkers.inkpaper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class PaperStars {
    private static final boolean LAB=Boolean.getBoolean("realwalkers.inkPaperPreviewLab");
    private static final ArrayList<Vector3f> STAGING=new ArrayList<>();
    private static final Vector3f SUM=new Vector3f();
    private static int quad;
    private static List<Vector3f> built=List.of();
    private static Frame frame;
    private static Object world;
    private static int picked=-1;
    private static final ArrayList<Link> LINKS=new ArrayList<>();
    private record Link(int a,int b){}
    private record Frame(Matrix4f clip,Matrix4f direction){}
    private record Pixel(int x,int y,Vec3 direction){}

    public static void begin(){
        if(!LAB)return;
        STAGING.clear();quad=0;SUM.zero();
    }
    public static void vertex(Vector3f point){
        if(!LAB)return;
        SUM.add(point);
        if(++quad==4){STAGING.add(new Vector3f(SUM).mul(.25f));quad=0;SUM.zero();}
    }
    public static void finish(){
        if(!LAB)return;
        var previous=built;
        built=quad==0?List.copyOf(STAGING):List.of();
        if(!previous.equals(built)){LINKS.clear();picked=-1;}
    }
    public static void visible(Matrix4f pose,Matrix4f projection){
        if(LAB&&!built.isEmpty())frame=new Frame(new Matrix4f(projection).mul(pose),new Matrix4f(pose).invert());
    }
    @SubscribeEvent public static void reset(RenderFrameEvent.Pre e){
        if(!LAB)return;
        frame=null;var m=Minecraft.getInstance();
        if(world!=m.level){world=m.level;LINKS.clear();picked=-1;}
    }
    static void connectAtCrosshair(Minecraft m){
        if(frame==null||m.player==null)return;
        int w=m.getWindow().getGuiScaledWidth(),h=m.getWindow().getGuiScaledHeight();
        int best=-1,dist=13*13;
        for(int i=0;i<built.size();i++){
            var p=project(i,w,h);if(p==null)continue;
            int dx=p.x-w/2,dy=p.y-h/2;int square=dx*dx+dy*dy;
            if(square<dist&&visibleFromPlayer(m,p,w,h)){best=i;dist=square;}
        }
        if(best<0)return;
        if(picked>=0&&picked!=best){
            var link=new Link(Math.min(picked,best),Math.max(picked,best));
            if(!LINKS.contains(link)){if(LINKS.size()==24)LINKS.removeFirst();LINKS.add(link);}
            org.slf4j.LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER STAR_LINK a={} b={} renderedStars={}",link.a,link.b,built.size());
        }
        picked=best;
        org.slf4j.LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER STAR_PICK actualRenderedId={}",best);
    }
    private static Pixel project(int i,int w,int h){
        var c=built.get(i);
        var p=frame.clip.transform(new Vector4f(c.x,c.y,c.z,1));
        if(p.w<=.01f||Math.abs(p.x)>p.w||Math.abs(p.y)>p.w)return null;
        return new Pixel(Math.round(w*(.5f+.5f*p.x/p.w)),Math.round(h*(.5f-.5f*p.y/p.w)),null);
    }
    private static boolean visibleFromPlayer(Minecraft m,Pixel q,int w,int h){
        if(m.player==null||m.level==null||!m.options.getCameraType().isFirstPerson())return false;
        var eye=m.gameRenderer.getMainCamera().getPosition();
        // A camera-space ray; do not outline stars behind loaded local geometry.
        var look=m.player.getLookAngle();
        var horizontal=look.cross(new Vec3(0,1,0)).normalize();
        var up=horizontal.cross(look).normalize();
        if(horizontal.lengthSqr()<.01)return false;
        double tan=Math.tan(Math.toRadians(m.options.fov().get())*.5);
        var dir=look.add(horizontal.scale((2.*q.x/w-1)*tan*w/h)).add(up.scale((1-2.*q.y/h)*tan)).normalize();
        return m.level.clip(new ClipContext(eye,eye.add(dir.scale(96)),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,m.player)).getType()==HitResult.Type.MISS;
    }
    @SubscribeEvent public static void draw(RenderGuiEvent.Post e){
        if(frame==null||(!LAB)||(picked<0&&LINKS.isEmpty()))return;
        var g=e.getGuiGraphics();int w=g.guiWidth(),h=g.guiHeight();var m=Minecraft.getInstance();
        if(m.screen!=null)return;
        for(var s:LINKS){
            var a=project(s.a,w,h);var b=project(s.b,w,h);
            if(a!=null&&b!=null&&visibleFromPlayer(m,a,w,h)&&visibleFromPlayer(m,b,w,h)){
                int steps=Math.min(800,Math.max(Math.abs(a.x-b.x),Math.abs(a.y-b.y)));
                for(int i=0;i<steps;i+=2){
                    int x=a.x+(b.x-a.x)*i/steps,y=a.y+(b.y-a.y)*i/steps;
                    g.fill(x,y,x+1,y+1,0xc6e8d5a4);
                }
            }
        }
        if(picked>=0){var p=project(picked,w,h);
            if(p!=null&&visibleFromPlayer(m,p,w,h)){g.fill(p.x-3,p.y,p.x-1,p.y+1,0xfff9daa5);g.fill(p.x+2,p.y,p.x+4,p.y+1,0xfff9daa5);}
        }
    }
    private PaperStars(){}
}

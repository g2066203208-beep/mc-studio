package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.api.client.ScreenOverlay;
import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.api.scene.PlaceSurface;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.Projector;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Moves the actual native inventory panel, not a second render or a fake set of slots.
 * All geometry and hit testing use GUI pixels, independent of framebuffer scale. */
public final class InventoryPlacement {
    private static final Logger LOG=LoggerFactory.getLogger("MCStudio/InventoryPlacement");
    private static final Set<String> NAMESPACES=Set.of("handson_chest","handson_vanilla","handson_delight",
        "handson_furniture","handson_fishing","handson_letsdo");
    private static final int MARGIN=4, PAD=9;
    private static final Properties PREFS=new Properties();
    private static boolean loaded;
    private static ClientStation station;
    private static Rect current;
    private static int lastW,lastH;
    private static long sampled;
    private static double zoom=1.0;
    private static int overlap;
    private static List<Rect> obstacles=List.of();
    private static String lastReport="";
    private static final java.util.Map<String,String> nodeReports=new java.util.HashMap<>();
    private InventoryPlacement(){}

    public record Rect(int x,int y,int w,int h) {
        int right(){return x+w;}
        int bottom(){return y+h;}
        int intersection(Rect b){
            return Math.max(0,Math.min(right(),b.right())-Math.max(x,b.x))
                *Math.max(0,Math.min(bottom(),b.bottom())-Math.max(y,b.y));
        }
    }

    public static boolean supports(ClientStation s){
        return s!=null && NAMESPACES.contains(s.type().id().getNamespace());
    }
    private static Path path(){
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config/mcstudio-handson-inventory.properties");
    }
    private static void load(){
        if(loaded)return;
        loaded=true;
        try{
            if(Files.isRegularFile(path()))try(var in=Files.newInputStream(path())){PREFS.load(in);}
        }catch(IOException ex){LOG.warn("Unable to read inventory positions",ex);}
    }
    private static void save(){
        try{
            Files.createDirectories(path().getParent());
            try(var out=Files.newOutputStream(path())){PREFS.store(out,"MC Studio Hands-On inventory positions (normalized GUI coordinates)");}
        }catch(IOException ex){LOG.warn("Unable to save inventory positions",ex);}
    }
    private static String key(ClientStation s){return s.type().id().toString();}
    public static void reset(){
        station=null;current=null;sampled=0;zoom=1.0;overlap=0;lastReport="";
        obstacles=List.of();nodeReports.clear();
    }
    public static void remember(ClientStation s,int w,int h,Rect rect){
        if(!supports(s)||rect==null)return;
        load();
        PREFS.setProperty(key(s),clamp01((double)rect.x()/Math.max(1,w-rect.w()))+","
            +clamp01((double)rect.y()/Math.max(1,h-rect.h())));
        save();
    }
    public static void forget(ClientStation s){
        if(!supports(s))return;
        load();PREFS.remove(key(s));save();current=null;sampled=0;zoom=1.0;
    }
    private static double clamp01(double v){return Math.max(0,Math.min(1,v));}
    private static int clamp(int v,int lo,int hi){return Math.max(lo,Math.min(hi,v));}
    private static Rect bounded(int x,int y,int w,int h,int pw,int ph){
        int maxX=Math.max(0,w-pw),maxY=Math.max(0,h-ph);
        return new Rect(clamp(x,Math.min(MARGIN,maxX),Math.max(Math.min(MARGIN,maxX),maxX-MARGIN)),
            clamp(y,Math.min(MARGIN,maxY),Math.max(Math.min(MARGIN,maxY),maxY-MARGIN)),pw,ph);
    }
    private static Rect desired(ClientStation s,int w,int h,int pw,int ph){
        load();
        try{
            String[] xy=PREFS.getProperty(key(s),"").split(",");
            if(xy.length==2){
                double x=Double.parseDouble(xy[0]),y=Double.parseDouble(xy[1]);
                if(Double.isFinite(x)&&Double.isFinite(y))
                    return bounded((int)Math.round(x*(w-pw)),(int)Math.round(y*(h-ph)),w,h,pw,ph);
            }
        }catch(NumberFormatException ignored){}
        return bounded((w-pw)/2,h-ph-MARGIN,w,h,pw,ph);
    }
    private static void point(List<Vector2f> points,ClientStation s,float x,float y,float z){
        Vector2f p=Projector.toScreen(s.toWorld(x,y,z));
        if(p!=null&&Float.isFinite(p.x)&&Float.isFinite(p.y))points.add(p);
    }
    private static void nodePoints(List<Vector2f> points,ClientStation s,NodeInstance node){
        Box b=node.collider();
        if(b==null||!node.isEnabled()||(!node.isVisible()&&!node.definition().trigger()))return;
        for(float x:new float[]{b.from().x(),b.to().x()})
            for(float y:new float[]{b.from().y(),b.to().y()})
                for(float z:new float[]{b.from().z(),b.to().z()}){
                    Vector3f v=node.pickMatrix().transformPosition(new Vector3f(x,y,z));
                    point(points,s,v.x,v.y,v.z);
                }
    }
    private static List<Rect> project(ClientStation s,ScreenOverlay overlay,int w,int h){
        List<Rect> out=new ArrayList<>();
        List<Vector2f> points=new ArrayList<>();
        if(Projector.isValid()&&s.scene()!=null){
            for(NodeInstance n:s.scene().nodes())nodePoints(points,s,n);
            for(NodeInstance n:s.scene().placedNodes())nodePoints(points,s,n);
            s.scene().definition().placing().ifPresent(placing->{
                int index=0;
                for(PlaceSurface surf:placing.surfaces()){
                    var move=s.scene().surfaceMove(index++);
                    for(float x:new float[]{surf.from().x(),surf.to().x()})
                        for(float y:new float[]{surf.height(),surf.height()+Math.min(8,Math.max(0,surf.clearance()))})
                            for(float z:new float[]{surf.from().y(),surf.to().y()}){
                                Vector3f v=new Vector3f(x,y,z);
                                if(move!=null)move.transformPosition(v);
                                point(points,s,v.x,v.y,v.z);
                            }
                }
            });
            // Non-pickable shell geometry and empty drop zones also need a protected work area.
            if(!s.isHeld()){
                float top=Math.max(16,s.scene().definition().workPlane()+3);
                float right=s.type().id().getPath().startsWith("large_")&&
                    s.type().id().getNamespace().equals("handson_chest")?32:16;
                for(float x:new float[]{0,right})for(float y:new float[]{0,top})
                    for(float z:new float[]{0,16})point(points,s,x,y,z);
            }
            if(points.isEmpty())point(points,s,8,s.scene().definition().workPlane(),8);
        }
        if(!points.isEmpty()){
            float lx=Float.POSITIVE_INFINITY,ly=Float.POSITIVE_INFINITY,hx=Float.NEGATIVE_INFINITY,hy=Float.NEGATIVE_INFINITY;
            for(Vector2f p:points){lx=Math.min(lx,p.x);ly=Math.min(ly,p.y);hx=Math.max(hx,p.x);hy=Math.max(hy,p.y);}
            int x0=clamp((int)Math.floor(lx)-PAD,0,w),y0=clamp((int)Math.floor(ly)-PAD,0,h);
            int x1=clamp((int)Math.ceil(hx)+PAD,0,w),y1=clamp((int)Math.ceil(hy)+PAD,0,h);
            if(x1>x0&&y1>y0)out.add(new Rect(x0,y0,x1-x0,y1-y0));
        }
        // Beside overlays (recipe books etc.) can reserve GUI space too. Modal overlays intentionally own the screen.
        if(overlay!=null&&overlay.beside()){
            int step=12;
            for(int y=0;y<h;y+=step)for(int x=0;x<w;x+=step)
                if(overlay.contains(x+step/2.0,y+step/2.0))
                    out.add(new Rect(x,y,Math.min(step,w-x),Math.min(step,h-y)));
        }
        return out;
    }
    private static int overlap(Rect r){
        int total=0;
        for(Rect o:obstacles)total+=r.intersection(o);
        return total;
    }
    private static long cost(Rect r,Rect want){
        long dx=r.x()-want.x(),dy=r.y()-want.y();
        return overlap(r)*10_000_000L+dx*dx+dy*dy;
    }
    private static Rect best(Rect want,int w,int h,int pw,int ph){
        if(overlap(want)==0)return want;
        Rect result=want;long score=cost(want,want);
        int mx=Math.max(0,w-pw-MARGIN),my=Math.max(0,h-ph-MARGIN);
        // Sample a bounded grid, plus exact alignment to obstruction edges.
        var xs=new java.util.TreeSet<Integer>();var ys=new java.util.TreeSet<Integer>();
        xs.add(MARGIN);xs.add(mx);xs.add(want.x());ys.add(MARGIN);ys.add(my);ys.add(want.y());
        int dx=Math.max(8,mx/40),dy=Math.max(8,my/32);
        for(int x=MARGIN;x<=mx;x+=dx)xs.add(x);
        for(int y=MARGIN;y<=my;y+=dy)ys.add(y);
        if(!obstacles.isEmpty()){
            Rect o=obstacles.getFirst();
            xs.add(o.x()-pw);xs.add(o.right());ys.add(o.y()-ph);ys.add(o.bottom());
        }
        for(int x:xs)for(int y:ys){
            Rect candidate=bounded(x,y,w,h,pw,ph);
            long value=cost(candidate,want);
            if(value<score){score=value;result=candidate;}
        }
        return result;
    }
    public static Rect layout(ClientStation s,ScreenOverlay overlay,int w,int h,int pw,int ph,
                              boolean free,Integer dragX,Integer dragY){
        if(station!=s){reset();station=s;}
        boolean resize=w!=lastW||h!=lastH;
        lastW=w;lastH=h;
        long now=System.nanoTime();
        boolean dragging=dragX!=null&&dragY!=null;
        if(current!=null&&!resize&&!dragging&&!free)return current;
        if(current!=null&&!resize&&!dragging&&now-sampled<120_000_000L)return current;
        if(resize||now-sampled>=120_000_000L||current==null){
            obstacles=project(s,overlay,w,h);sampled=now;
        }
        Rect want=dragging?bounded(dragX,dragY,w,h,pw,ph):desired(s,w,h,pw,ph);
        // Keep a safe previous placement while the operator is using it, rather than chasing animated nodes.
        if(!dragging&&!resize&&current!=null&&overlap(current)==0&&overlap(want)>0)want=current;
        current=best(want,w,h,pw,ph);
        overlap=overlap(current);
        if(overlap>0&&free&&!dragging&&w>=pw+MARGIN&&h>=ph+MARGIN&&zoom<2.8)
            zoom=Math.min(2.8,zoom+0.06);
        if("1".equals(System.getenv("MCSTUDIO_UI_TEST"))){
            var window=Minecraft.getInstance().getWindow();
            double sx=(double)window.getWidth()/Math.max(1,w),sy=(double)window.getHeight()/Math.max(1,h);
            String report=key(s)+" "+Math.round((current.x()+88)*sx)+" "+Math.round((current.y()+9)*sy)
                +" "+Math.round((current.x()+16)*sx)+" "+Math.round((current.y()+26)*sy)
                +" "+Math.round((current.x()+34)*sx)+" "+Math.round((current.y()+26)*sy)+" "+overlap;
            if(!report.equals(lastReport)){lastReport=report;LOG.info("MCSTUDIO_PANEL {}",report);}
            if(Projector.isValid()&&s.scene()!=null){
                for(NodeInstance node:s.scene().nodes()){
                    Box b=node.collider();
                    if(b==null||!node.isEnabled())continue;
                    Vector3f pos=node.pickMatrix().transformPosition(new Vector3f(
                        (b.from().x()+b.to().x())/2,(b.from().y()+b.to().y())/2,(b.from().z()+b.to().z())/2));
                    Vector2f screen=Projector.toScreen(s.toWorld(pos.x,pos.y,pos.z));
                    if(screen==null||!Float.isFinite(screen.x)||!Float.isFinite(screen.y))continue;
                    String value=key(s)+" "+node.id()+" "+Math.round(screen.x*sx)+" "+Math.round(screen.y*sy);
                    if(!value.equals(nodeReports.put(node.id(),value)))LOG.info("MCSTUDIO_NODE {}",value);
                }
            }
        }
        return current;
    }
    public static double fov(ClientStation s,double original,float arrival){
        if(station!=s||!supports(s)||zoom<=1)return original;
        double expanded=2*Math.toDegrees(Math.atan(Math.tan(Math.toRadians(original)/2)*zoom));
        return original+(Math.min(120,expanded)-original)*Math.max(0,Math.min(1,arrival));
    }
}

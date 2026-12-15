package dev.aeroprobe;

import java.util.*;
import dev.realwalkers.city.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

/** F8 opens an interactive map of verified loaded terrain. Unknown ground stays masked. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class GodoneMapRoadEditor {
    private static boolean down;
    @SubscribeEvent public static void tick(ClientTickEvent.Post ignored){
        var mc=Minecraft.getInstance();long handle=mc.getWindow().getWindow();
        boolean press=InputConstants.isKeyDown(handle,GLFW.GLFW_KEY_F8);
        if(press&&!down&&mc.screen==null&&mc.player!=null&&mc.level!=null&&mc.getSingleplayerServer()!=null){
            open(mc);
        }
        down=press;
    }

    static void open(Minecraft mc){
        if(mc.player!=null&&mc.level!=null&&mc.getSingleplayerServer()!=null)
            mc.setScreen(new Editor(mc.player.getX(),mc.player.getZ()));
    }
    static final class Editor extends Screen {
        final ArrayList<RoadSurfacePlanner.Point> pts=new ArrayList<>();
        List<RoadSurfacePlanner.Point> trail=List.of();
        List<TradePavingPlan.Paver> preview=List.of();
        double cx,cz,zoom=2.0;
        int lx,ly,rx,ry, scan,sessionTick;
        String status="左键落点 · 中/右键拖地图 · 滚轮缩放 · 撤回可重选";
        private record Tile(int color,int time){}
        final LinkedHashMap<Long,Tile> tiles=new LinkedHashMap<>();
        Button go,undo; boolean busy,draftOnly;
        Editor(double x,double z){super(Component.literal("Godone · 地图铺路"));cx=x;cz=z;}
        @Override public boolean isPauseScreen(){return false;}
        @Override protected void init(){
            lx=10; ly=37; rx=Math.max(lx+30,width-10); ry=Math.max(ly+20,height-69);
            go=addRenderableWidget(Button.builder(Component.literal("确认铺设"),b->submit()).bounds(10,height-26,88,20).build());
            undo=addRenderableWidget(Button.builder(Component.literal("撤最后一点"),b->undo()).bounds(105,height-26,92,20).build());
            if(width>=270)addRenderableWidget(Button.builder(Component.literal("回到玩家"),b->{
                if(minecraft.player!=null){cx=minecraft.player.getX();cz=minecraft.player.getZ();}
            }).bounds(204,height-26,75,20).build());
            updateButtons();
        }
        private int mx(){return (lx+rx)/2;}
        private int mz(){return (ly+ry)/2;}
        private double wx(double sx){return cx+(sx-mx())/zoom;}
        private double wz(double sy){return cz+(sy-mz())/zoom;}
        private int sx(double x){return (int)Math.round(mx()+(x-cx)*zoom);}
        private int sy(double z){return (int)Math.round(mz()+(z-cz)*zoom);}
        private boolean inside(double x,double y){return x>=lx&&x<rx&&y>=ly&&y<ry;}
        private void updateButtons(){if(go!=null){go.active=!draftOnly&&!busy&&pts.size()>=2&&!trail.isEmpty();undo.active=!busy&&!pts.isEmpty();}}
        private void validateDraft(){
            trail=List.of();preview=List.of();
            if(pts.size()>1)try{trail=MapRoadEditorPlan.line(pts);preview=MapRoadEditorPlan.footprint(pts,0);status="草案："+(trail.size()-1)+" 格中心线，宽 5 格；确认后先预检。";}
                catch(IllegalArgumentException e){trail=List.of();preview=List.of();status=e.getMessage();}
            else status="再选至少一个点。";
            updateButtons();
        }
        // Package-private read-only/interaction conveniences for an explicit developer UI proof.
        void proofDraftOnly(){draftOnly=true;go.setMessage(Component.literal("只拍草案"));updateButtons();}
        int proofCount(){return pts.size();}
        boolean proofHasTemplate(){return !trail.isEmpty()&&!preview.isEmpty();}
        String proofStatus(){return status;}
        List<RoadSurfacePlanner.Point> proofPoints(){return List.copyOf(pts);}
        boolean proofMapClick(RoadSurfacePlanner.Point p){
            int x=sx(p.x()+.5),y=sy(p.z()+.5);
            return inside(x,y)&&mouseClicked(x,y,0);
        }
        boolean proofUndoClick(){return undo.active&&mouseClicked(undo.getX()+5,undo.getY()+5,0);}
        boolean proofConfirmClick(){return go.active&&mouseClicked(go.getX()+5,go.getY()+5,0);}
        private void undo(){if(!busy&&!pts.isEmpty()){pts.removeLast();validateDraft();}}
        private void submit(){
            if(draftOnly||busy||pts.size()<2||trail.isEmpty())return;
            var mc=minecraft; var server=mc.getSingleplayerServer();var player=mc.player;
            if(server==null||player==null){status="仅单人世界可使用。";return;}
            busy=true;updateButtons();status="已提交当前路线，检查中……";
            MapRoadEditorRuntime.submit(server,player.getUUID(),pts,msg->mc.execute(()->{
                status=msg;
                if(!msg.startsWith("预检中")&&!msg.startsWith("预检通过")){busy=false;updateButtons();}
            }));
        }
        @Override public boolean mouseClicked(double x,double y,int button){
            if(button==0&&inside(x,y)&&!busy){
                if(pts.size()>=MapRoadEditorPlan.MAX_POINTS){status="一次最多选 32 个点。";return true;}
                var p=new RoadSurfacePlanner.Point((int)Math.floor(wx(x)),(int)Math.floor(wz(y)));
                if(pts.isEmpty()||!pts.getLast().equals(p)){pts.add(p);validateDraft();}
                return true;
            }
            return super.mouseClicked(x,y,button);
        }
        @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
            if((button==1||button==2)&&inside(x,y)){cx=Math.max(-29_999_000,Math.min(29_999_000,cx-dx/zoom));cz=Math.max(-29_999_000,Math.min(29_999_000,cz-dy/zoom));return true;}
            return super.mouseDragged(x,y,button,dx,dy);
        }
        @Override public boolean mouseScrolled(double x,double y,double xx,double yy){
            if(inside(x,y)){
                double a=wx(x), b=wz(y);
                zoom=Math.max(.12,Math.min(18,zoom*Math.pow(1.22,yy)));
                cx=a-(x-mx())/zoom;cz=b-(y-mz())/zoom;return true;
            }
            return super.mouseScrolled(x,y,xx,yy);
        }
        @Override public void tick(){sessionTick++;}
        private int sample(int x,int z){
            var level=minecraft.level;if(level==null)return 0;
            var chunk=level.getChunkSource().getChunk(x>>4,z>>4,ChunkStatus.FULL,false);
            if(chunk==null)return 0;
            int y=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x&15,z&15);
            if(y<level.getMinBuildHeight())return 0xff202c37;
            var at=new BlockPos(x,y,z);var color=chunk.getBlockState(at).getMapColor(level,at).col;
            return color==0?0xff78818a:0xff000000|color;
        }
        private void terrain(GuiGraphics gr){
            int d=1;while(d*zoom<7)d*=2;
            int ax=Math.floorDiv((int)Math.floor(wx(lx)),d)*d, az=Math.floorDiv((int)Math.floor(wz(ly)),d)*d;
            int bx=(int)Math.ceil(wx(rx)), bz=(int)Math.ceil(wz(ry));
            int cols=(bx-ax)/d+1, rows=(bz-az)/d+1,n=Math.max(1,cols*rows);
            if(tiles.size()>7500)tiles.clear();
            for(int k=0;k<Math.min(192,n);k++){
                int i=Math.floorMod(scan+k,n);int x=ax+(i%cols)*d,z=az+(i/cols)*d;
                int xx=x+d/2,zz=z+d/2;long key=net.minecraft.world.level.ChunkPos.asLong(xx,zz);
                var t=tiles.get(key);int refresh=t==null?0:t.color==0?12:80;
                if(t==null||sessionTick-t.time>=refresh)tiles.put(key,new Tile(sample(xx,zz),sessionTick));
            }
            scan=Math.floorMod(scan+192,n);
            for(int z=az;z<=bz;z+=d)for(int x=ax;x<=bx;x+=d){
                var t=tiles.get(net.minecraft.world.level.ChunkPos.asLong(x+d/2,z+d/2));
                int x0=sx(x),z0=sy(z),x1=sx(x+d),z1=sy(z+d);
                gr.fill(x0,z0,x1,z1,t==null||t.color==0?0xff1b2b39:t.color);
            }
            int grid=16;while(grid*zoom<18)grid*=2;
            for(int x=Math.floorDiv(ax,grid)*grid;x<=bx;x+=grid)gr.vLine(sx(x),ly,ry,0x4cffffff);
            for(int z=Math.floorDiv(az,grid)*grid;z<=bz;z+=grid)gr.hLine(lx,rx,sy(z),0x4cffffff);
        }
        private void dot(GuiGraphics g,int x,int y,int r,int rgb){g.fill(x-r,y-r,x+r+1,y+r+1,rgb);}
        /** Screen.render() draws its vanilla blur/menu backdrop immediately before widgets;
         * our opaque map has already drawn its own backdrop and foreground, so do not blur it.
         */
        @Override public void renderBackground(GuiGraphics gr,int mouseX,int mouseY,float pt){}
        @Override public void render(GuiGraphics gr,int mouseX,int mouseY,float pt){
            gr.fill(0,0,width,height,0xff101923);
            gr.drawString(font,title,10,7,0xfff5cc81);
            gr.drawString(font,"原生加载地表 · 深蓝格为未加载 · 比例 "+String.format(Locale.ROOT,"%.2f",zoom)+" px/格",10,21,0xffb8cad6);
            gr.enableScissor(lx,ly,rx,ry);terrain(gr);
            for(var p:preview){var q=p.point();int x=sx(q.x()),y=sy(q.z());gr.fill(x,y,Math.max(x+1,sx(q.x()+1)),Math.max(y+1,sy(q.z()+1)),p.shoulder()?0x70e9914b:0x9aebbc6c);}
            for(var p:trail){
                int a=sx(p.x()+.5),b=sy(p.z()+.5),r=Math.max(1,(int)(zoom/2)+1);
                dot(gr,a,b,r,0xfff5c170);
            }
            if(minecraft.player!=null)dot(gr,sx(minecraft.player.getX()),sy(minecraft.player.getZ()),2,0xff4bd9ff);
            for(int i=0;i<pts.size();i++){
                var p=pts.get(i);int x=sx(p.x()+.5),y=sy(p.z()+.5);
                dot(gr,x,y,4,0xffcb7238);gr.drawString(font,Integer.toString(i+1),x+5,y-5,0xffffedd8);
            }
            gr.disableScissor();
            if(inside(mouseX,mouseY))gr.drawString(font,"指针 X "+(int)Math.floor(wx(mouseX))+" / Z "+(int)Math.floor(wz(mouseY)),10,ry+5,0xffbed5e2);
            if(!pts.isEmpty()){var p=pts.getLast();gr.drawString(font,"点 "+pts.size()+"：X "+p.x()+" / Z "+p.z(),10,ry+16,0xfff2d8a4);}
            gr.drawString(font,font.plainSubstrByWidth(status,width-20),10,ry+29,0xffe4ecf2);
            super.render(gr,mouseX,mouseY,pt);
        }
    }
}

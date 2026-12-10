package dev.reme.livingskin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import java.util.*;
/** On-device editor, works directly against the decoded skin. */
public final class SkinEditor extends Screen {
    private int playerIndex,selected,stage,first=-1,x,y,w,h,lid=-1,pupil=-1,unit,ax,ay;
    private boolean manualPupil,preview=true;
    private int page,surfaceIndex;
    private SurfaceMotion.Kind surfaceKind;
    private AutoSkinRuntime.Snapshot snap;
    private AbstractClientPlayer player;
    private String status="";
    public SkinEditor(){super(Component.literal("Living Skin Studio"));com.mojang.logging.LogUtils.getLogger().info("LIVING_SKIN_STUDIO_OPEN");}
    private List<AbstractClientPlayer> players(){
        if(minecraft.level==null)return List.of();
        var list=new ArrayList<AbstractClientPlayer>(minecraft.level.players());
        list.sort(Comparator.comparing(p->p==minecraft.player?"":p.getGameProfile().getName()));
        return list;
    }
    private void refresh(){
        var all=players();player=all.isEmpty()?null:all.get(Math.floorMod(playerIndex,all.size()));
        snap=player==null?null:AutoSkinRuntime.inspect(player);
        selected=snap==null||snap.plan().eyes().isEmpty()?0:Math.floorMod(selected,snap.plan().eyes().size());
        surfaceIndex=snap==null||snap.surfaces().isEmpty()?0:Math.floorMod(surfaceIndex,snap.surfaces().size());
    }
    private void button(String s,int bx,int by,int bw,Runnable action){
        addRenderableWidget(Button.builder(Component.literal(s),b->action.run()).bounds(bx,by,bw,18).build());
    }
    private String pkey(){return "player."+player.getUUID();}
    private String skey(){return "skin."+snap.hash();}
    private String ekey(){var e=snap.plan().eyes().get(selected);return pkey()+".eye."+e.x()+"_"+e.y()+".enabled";}
    private String toggleText(String name,String key){return name+": "+(AutoSkinRuntime.option(key)?"ON":"OFF");}
    private void toggle(String key){status=AutoSkinRuntime.setOption(key,!AutoSkinRuntime.option(key))?"Saved":"Could not save";rebuild();}
    private void rebuild(){clearWidgets();init();}
    @Override protected void init(){
        refresh();unit=Math.max(1,Math.min(5,Math.min((height-60)/64,(width-160)/64)));ax=8;ay=34;
        int bx=ax+64*unit+8,bw=Math.max(70,width-bx-8),by=32;
        int step=Math.min(20,Math.max(17,(height-48)/6));
        button("Next player",bx,by,bw,()->{playerIndex++;selected=0;surfaceIndex=0;stage=0;rebuild();});by+=step;
        button(new String[]{"Options >","Eyes >","Surfaces >","Presets >"}[page],bx,by,bw,()->{page=(page+1)%4;stage=0;rebuild();});by+=step;
        if(page==0){
            button(toggleText("All","enabled"),bx,by,bw,()->toggle("enabled"));by+=step;
            button(toggleText("Remote","remote"),bx,by,bw,()->toggle("remote"));by+=step;
            if(snap!=null){
                button(toggleText("Player",pkey()+".enabled"),bx,by,bw,()->toggle(pkey()+".enabled"));by+=step;
                button(toggleText("Skin",skey()+".enabled"),bx,by,bw,()->toggle(skey()+".enabled"));
            }
        }else if(snap!=null){
            int half=(bw-2)/2;
            if(page==1){
                if(!snap.plan().eyes().isEmpty()){
                    button("Eye "+(selected+1)+"/"+snap.plan().eyes().size()+" >",bx,by,bw,()->{selected++;rebuild();});by+=step;
                    button(toggleText("Selected eye",ekey()),bx,by,bw,()->toggle(ekey()));by+=step;
                }
                button("Add blink",bx,by,half,()->begin(false));button("Add pupil",bx+half+2,by,bw-half-2,()->begin(true));by+=step;
                button("Undo",bx,by,half,()->{status=AutoSkinRuntime.undoMark(snap)?"Saved":"No mark / save failed";stage=0;rebuild();});
                button("Reset",bx+half+2,by,bw-half-2,()->{status=AutoSkinRuntime.clearMarks(snap)?"Saved":"Save failed";stage=0;rebuild();});
            }else if(page==3){
                button("AUTO (recommended)",bx,by,bw,()->selectPreset(PresetEyes.Mode.AUTO));by+=step;
                button("Head eyes",bx,by,half,()->selectPreset(PresetEyes.Mode.HEAD));button("Multi-eye",bx+half+2,by,bw-half-2,()->selectPreset(PresetEyes.Mode.MULTI));by+=step;
                button("Manual only",bx,by,half,()->selectPreset(PresetEyes.Mode.MANUAL));button("Original",bx+half+2,by,bw-half-2,()->selectPreset(PresetEyes.Mode.ORIGINAL));
            }else{
                if(!snap.surfaces().isEmpty()){
                    button("Surface "+(surfaceIndex+1)+"/"+snap.surfaces().size()+" >",bx,by,bw,()->{surfaceIndex++;rebuild();});by+=step;
                    var m=snap.surfaces().get(surfaceIndex);String key=pkey()+".surface."+m.x()+"_"+m.y()+".enabled";
                    button(toggleText("Selected",key),bx,by,bw,()->toggle(key));by+=step;
                }
                button("Hair",bx,by,half,()->beginSurface(SurfaceMotion.Kind.HAIR));button("Cloth",bx+half+2,by,bw-half-2,()->beginSurface(SurfaceMotion.Kind.CLOTH));by+=step;
                button("Undo",bx,by,half,()->{status=AutoSkinRuntime.undoSurface(snap)?"Saved":"No mark / save failed";stage=0;rebuild();});
                button("Reset",bx+half+2,by,bw-half-2,()->{status=AutoSkinRuntime.clearSurfaces(snap)?"Saved":"Save failed";stage=0;rebuild();});
            }
        }
        button(preview?"Live ON":"Live OFF",width-141,6,69,()->{preview=!preview;rebuild();});
        button("Close",width-68,6,60,this::onClose);
    }
    private void selectPreset(PresetEyes.Mode mode){
        status=AutoSkinRuntime.setPreset(snap,mode)?"Preset saved: "+mode.name():"Save failed";
        selected=0;surfaceIndex=0;stage=0;rebuild();
    }
    private void beginSurface(SurfaceMotion.Kind kind){surfaceKind=kind;stage=1;first=-1;status="Select two corners on one UV face";}
    private void begin(boolean withPupil){surfaceKind=null;manualPupil=withPupil;stage=1;first=-1;status="Click first corner";}
    private void finish(int back){
        var mark=new ManualEyes.Mark(x,y,w,h,lid,manualPupil?pupil:-1,back);
        if(ManualEyes.make(snap.pixels(),snap.slim(),mark)==null){status="Invalid region / samples; use one UV face";stage=0;return;}
        status=AutoSkinRuntime.addMark(snap,mark)?"Saved skin annotation":"Invalid, hidden, alpha mismatch or save failed";stage=0;rebuild();
    }
    @Override public boolean mouseClicked(double mx,double my,int button){
        if(button==0&&snap!=null&&mx>=ax&&my>=ay&&mx<ax+64*unit&&my<ay+64*unit){
            int px=(int)(mx-ax)/unit,py=(int)(my-ay)/unit,i=py*64+px;
            if(stage==1){first=i;stage=2;status="Click opposite corner";}
            else if(stage==2){x=Math.min(first%64,px);y=Math.min(first/64,py);w=Math.abs(first%64-px)+1;h=Math.abs(first/64-py)+1;if(surfaceKind!=null){status=AutoSkinRuntime.addSurface(snap,new SurfaceMotion.Mark(surfaceKind,x,y,w,h))?"Surface saved":"Invalid / overlaps eye";stage=0;surfaceKind=null;rebuild();}else{stage=3;status="Sample eyelid color (same UV face)";}}
            else if(stage==3){lid=i;if(manualPupil){stage=4;status="Sample pupil color inside rectangle";}else finish(-1);}
            else if(stage==4){pupil=i;stage=5;status="Sample pupil-free backing color";}
            else if(stage==5)finish(i);
            else for(int j=0;j<snap.plan().eyes().size();j++){var e=snap.plan().eyes().get(j);if(px>=e.x()&&px<e.x()+e.patch().width()&&py>=e.y()&&py<e.y()+e.patch().height()){selected=j;rebuild();break;}}
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta){
        g.fill(0,0,width,height,0xf0192028);g.drawString(font,"LIVING SKIN / STUDIO",8,9,0xffc4e9c8);
        if(snap==null){g.drawString(font,"Skin not loaded. Try next player.",8,40,0xffeeeeee);}
        else{
            g.drawString(font,player.getGameProfile().getName()+" / "+(snap.slim()?"Alex":"Steve")+" / "+AutoSkinRuntime.preset(snap)+" / "+snap.plan().eyes().size()+" eyes",8,22,0xffcccccc);
            int[] a=snap.pixels();
            for(int yy=0;yy<64;yy++)for(int xx=0;xx<64;xx++){
                int c=a[yy*64+xx];int q=((xx+yy)%2==0?0xff303942:0xff454f58);
                g.fill(ax+xx*unit,ay+yy*unit,ax+(xx+1)*unit,ay+(yy+1)*unit,((c>>>24)==0?q:ContinuousEye.over(q,c)));
            }
            if(preview&&stage==0){
                int[] atlas=AutoEyes.upscale(a,unit);double t=System.nanoTime()*1e-9;
                for(var m:snap.surfaces())SurfaceMotion.paint(atlas,a,unit,m,t,.14,1);
                for(var e:snap.plan().eyes())AutoEyes.paint(atlas,unit,e,new ContinuousEye.Pose(Math.sin(t)*.45,Math.sin(t*.63)*.25,1+Math.sin(t*.8)*.2,SurfaceMotion.blink(t,SurfaceMotion.group(e,snap.slim()))));
                int side=64*unit;
                for(int j=0;j<side;j++)for(int i=0;i<side;i++){int c=atlas[j*side+i];if(c!=a[(j/unit)*64+i/unit]){
                    int q=((i/unit+j/unit)%2==0?0xff303942:0xff454f58);g.fill(ax+i,ay+j,ax+i+1,ay+j+1,ContinuousEye.over(q,c));}}
            }
            for(int i=0;i<snap.surfaces().size();i++){var m=snap.surfaces().get(i);g.renderOutline(ax+m.x()*unit,ay+m.y()*unit,m.w()*unit,m.h()*unit,page==2&&i==surfaceIndex?0xffffff44:0xff66aaff);}
            for(int i=0;i<snap.plan().eyes().size();i++){var e=snap.plan().eyes().get(i);
                g.renderOutline(ax+e.x()*unit,ay+e.y()*unit,e.patch().width()*unit,e.patch().height()*unit,page==1&&i==selected?0xffffff44:0xff36d9a3);
            }
            if(stage==2&&first>=0)g.renderOutline(ax+(first%64)*unit,ay+(first/64)*unit,unit,unit,0xffffdd44);
            if(stage>=3)g.renderOutline(ax+x*unit,ay+y*unit,w*unit,h*unit,0xffffdd44);
        }
        g.drawString(font,status,8,height-13,0xfff2d99d);
        super.render(g,mx,my,delta);
    }
    @Override public boolean isPauseScreen(){return false;}
}

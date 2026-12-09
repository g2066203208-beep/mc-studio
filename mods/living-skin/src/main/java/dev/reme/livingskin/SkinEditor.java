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
    private boolean manualPupil;
    private AutoSkinRuntime.Snapshot snap;
    private AbstractClientPlayer player;
    private String status="";
    public SkinEditor(){super(Component.literal("Living Skin Studio"));}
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
        button("Next player",bx,by,bw,()->{playerIndex++;selected=0;stage=0;rebuild();});by+=20;
        button(toggleText("All","enabled"),bx,by,bw,()->toggle("enabled"));by+=20;
        button(toggleText("Remote","remote"),bx,by,bw,()->toggle("remote"));by+=20;
        if(snap!=null){
            button(toggleText("Player",pkey()+".enabled"),bx,by,bw,()->toggle(pkey()+".enabled"));by+=20;
            button(toggleText("Skin",skey()+".enabled"),bx,by,bw,()->toggle(skey()+".enabled"));by+=20;
            if(!snap.plan().eyes().isEmpty()){
                button("Eye "+(selected+1)+"/"+snap.plan().eyes().size()+"  >",bx,by,bw,()->{selected++;rebuild();});by+=20;
                button(toggleText("Selected eye",ekey()),bx,by,bw,()->toggle(ekey()));by+=20;
            }
            // Compact two-column editing controls, so small GUI scales still fit.
            int half=(bw-2)/2;
            button("Add blink",bx,by,half,()->begin(false));button("Add pupil",bx+half+2,by,bw-half-2,()->begin(true));by+=20;
            button("Undo",bx,by,half,()->{status=AutoSkinRuntime.undoMark(snap)?"Saved":"No mark / save failed";stage=0;rebuild();});
            button("Reset",bx+half+2,by,bw-half-2,()->{status=AutoSkinRuntime.clearMarks(snap)?"Saved":"Save failed";stage=0;rebuild();});by+=20;
        }
        button("Close",width-68,6,60,this::onClose);
    }
    private void begin(boolean withPupil){manualPupil=withPupil;stage=1;first=-1;status="Click first corner";}
    private void finish(int back){
        var mark=new ManualEyes.Mark(x,y,w,h,lid,manualPupil?pupil:-1,back);
        if(ManualEyes.make(snap.pixels(),snap.slim(),mark)==null){status="Invalid region / samples; use one UV face";stage=0;return;}
        status=AutoSkinRuntime.addMark(snap,mark)?"Saved skin annotation":"Save failed";stage=0;rebuild();
    }
    @Override public boolean mouseClicked(double mx,double my,int button){
        if(button==0&&snap!=null&&mx>=ax&&my>=ay&&mx<ax+64*unit&&my<ay+64*unit){
            int px=(int)(mx-ax)/unit,py=(int)(my-ay)/unit,i=py*64+px;
            if(stage==1){first=i;stage=2;status="Click opposite corner";}
            else if(stage==2){x=Math.min(first%64,px);y=Math.min(first/64,py);w=Math.abs(first%64-px)+1;h=Math.abs(first/64-py)+1;stage=3;status="Sample eyelid color (same UV face)";}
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
            g.drawString(font,player.getGameProfile().getName()+" / "+(snap.slim()?"Alex":"Steve")+" / "+snap.plan().reason(),8,22,0xffcccccc);
            int[] a=snap.pixels();
            for(int yy=0;yy<64;yy++)for(int xx=0;xx<64;xx++){
                int c=a[yy*64+xx];int q=((xx+yy)%2==0?0xff303942:0xff454f58);
                g.fill(ax+xx*unit,ay+yy*unit,ax+(xx+1)*unit,ay+(yy+1)*unit,((c>>>24)==0?q:ContinuousEye.over(q,c)));
            }
            for(int i=0;i<snap.plan().eyes().size();i++){var e=snap.plan().eyes().get(i);
                g.renderOutline(ax+e.x()*unit,ay+e.y()*unit,e.patch().width()*unit,e.patch().height()*unit,i==selected?0xffffff44:0xff36d9a3);
            }
            if(stage==2&&first>=0)g.renderOutline(ax+(first%64)*unit,ay+(first/64)*unit,unit,unit,0xffffdd44);
            if(stage>=3)g.renderOutline(ax+x*unit,ay+y*unit,w*unit,h*unit,0xffffdd44);
        }
        g.drawString(font,status,8,height-13,0xfff2d99d);
        super.render(g,mx,my,delta);
    }
    @Override public boolean isPauseScreen(){return false;}
}

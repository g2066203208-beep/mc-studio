package dev.realwalkers;

import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class GodoneOriginScreen extends Screen {
    private record Card(GodoneOrigin.Kind kind,String id,String name,String icon,int tone,String story){}
    private static final int CREAM=0xfff2dcb0,INK=0xffefe0c3,MUTED=0xffbeaa98;
    private final Screen back;
    private final Consumer<GodoneOrigin.Choice> submit;
    private final List<Card> cards;
    private final String fault;
    private Card picked;
    private final long opened=System.nanoTime();
    private double seconds;
    private int left,W,infoY,cardW,cardH,rowY;
    private PixelButton confirm;
    public GodoneOriginScreen(Screen back,Consumer<GodoneOrigin.Choice> submit){this(back,submit,"");}
    public GodoneOriginScreen(Screen back,Consumer<GodoneOrigin.Choice> submit,String fault){
        super(Component.literal("Godone · 出生誓约"));
        this.back=back;this.submit=submit;this.fault=fault;var list=new ArrayList<Card>();
        for(var d:GodoneOrigin.catalogue())list.add(new Card(GodoneOrigin.Kind.EXISTING,d.id(),d.name(),d.icon(),d.color(),d.lore()));
        list.add(new Card(GodoneOrigin.Kind.RISING,"","无名神","question",0xffd7c4f3,"位置不明。似乎是刚刚诞生的神，尚未拥有神域。"));
        list.add(new Card(GodoneOrigin.Kind.GODLESS,"","无神","minecraft:dead_bush",0xfff29984,"没有神明庇护。原版极限模式，死亡后无法复活。"));
        cards=List.copyOf(list);
    }
    @Override protected void init(){
        W=Math.min(550,width-20);left=(width-W)/2;
        cardW=Math.max(16,(W-7*4)/8);cardH=Math.max(45,Math.min(Math.round(cardW*1.85f),height-108));
        rowY=Math.max(30,(height-cardH-73)/2);infoY=rowY+cardH+9;
        int rowX=(width-(8*cardW+28))/2;
        for(int i=0;i<cards.size();i++){
            var c=cards.get(i);
            addRenderableWidget(new PixelButton(rowX+i*(cardW+4),rowY,cardW,cardH,c.name,c,()->{picked=c;if(confirm!=null)confirm.active=true;}));
        }
        addRenderableWidget(new PixelButton(left,height-22,71,17,"返回设置",null,this::onClose));
        confirm=addRenderableWidget(new PixelButton(left+W-87,height-22,87,17,"确认开局",null,()->{
            if(picked!=null)submit.accept(GodoneOrigin.choose(picked.kind,picked.id));
        }));
        confirm.active=picked!=null;
    }
    public int previewCardX(int i){return (width-(8*cardW+28))/2+i*(cardW+4)+cardW/2;}
    public int previewCardY(){return rowY+cardH/2;}
    @Override public void onClose(){if(minecraft!=null)minecraft.setScreen(back);}
    private final class PixelButton extends AbstractButton{
        private final Card card;private final Runnable run;
        private float tiltX,tiltY,lift;
        PixelButton(int x,int y,int w,int h,String label,Card c,Runnable run){
            super(x,y,w,h,Component.literal(label));card=c;this.run=run;
        }
        @Override public void onPress(){run.run();}
        @Override protected void updateWidgetNarration(NarrationElementOutput o){defaultButtonNarrationText(o);}
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float dt){
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            boolean on=card!=null&&picked==card,hover=isHoveredOrFocused();
            int tone=card==null?CREAM:card.tone,edge=on?0xfff1c878:hover?0xffcca573:0xff86644f;
            g.fill(x+1,y+3,x+w+1,y+h+4,0x8d02080d);
            if(card!=null){
                float targetX=isHovered()?-11*net.minecraft.util.Mth.clamp((my-(y+h*.5f))/(h*.5f),-1,1):0;
                float targetY=isHovered()?14*net.minecraft.util.Mth.clamp((mx-(x+w*.5f))/(w*.5f),-1,1):0;
                tiltX+=(targetX-tiltX)*.22f;tiltY+=(targetY-tiltY)*.22f;
                lift+=((hover?3:on?1:0)-lift)*.23f;
                g.pose().pushPose();
                g.pose().translate(x+w*.5,y+h*.5-lift,12);
                g.pose().mulPose(Axis.XP.rotationDegrees(tiltX));
                g.pose().mulPose(Axis.YP.rotationDegrees(tiltY));
                g.pose().translate(-x-w*.5,-y-h*.5,0);
            }
            g.fill(x,y,x+w,y+h,0xff130e14);
            if(card!=null)g.pose().translate(0,0,1.25);
            if(card==null)g.fillGradient(x+1,y+1,x+w-1,y+h-1,hover?0xff704b31:0xff4b342b,0xff291e24);
            else g.fillGradient(x+1,y+1,x+w-1,y+h-1,on?0xff5a3d31:0xff3b2b2d,0xff201820);
            if(card!=null)g.pose().translate(0,0,1.25);
            frame(g,x+1,y+1,x+w-1,y+h-1,edge,0xff5d453b);
            if(card!=null){
                int midX=x+w/2, midY=y+h/2-3;
                int slot=Math.min(15,(w-7)/2);
                for(int dy=-slot;dy<slot;dy++){
                    int cut=Math.max(0,4-Math.min(dy+slot,slot-1-dy));
                    g.fill(midX-slot+cut,midY+dy,midX+slot-cut,midY+dy+1,0xff19141c);
                }
                g.pose().translate(0,0,1.25);
                g.fill(midX-slot+4,midY-slot,midX+slot-4,midY-slot+1,0xff9b7150);
                g.fill(midX-slot+4,midY+slot-1,midX+slot-4,midY+slot,0xff524033);
                diamond(g,midX,y+8,on?tone:0xff92705c);
                int ny=y+h-15;
                g.fill(x+5,ny-4,x+w-5,ny-3,0xff664c40);
                g.pose().translate(0,0,1.25);
                g.flush();
                GodoneOriginArt.emblem(g,card.icon,midX,midY,tone);
                var title=font.plainSubstrByWidth(card.name,w-6);
                g.drawCenteredString(font,title,midX,ny,on?CREAM:0xffd7c4ad);
                if(on)g.fill(midX-3,y+h-4,midX+3,y+h-3,edge);
                g.pose().popPose();
            }else g.drawCenteredString(font,getMessage(),x+w/2,y+(h-8)/2,active?tone:0xff78838c);
        }
    }
    private static void diamond(GuiGraphics g,int x,int y,int color){
        g.fill(x,y-2,x+1,y+3,color);g.fill(x-1,y-1,x+2,y+2,color);g.fill(x-2,y,x+3,y+1,color);
    }
    private static void frame(GuiGraphics g,int x,int y,int right,int bottom,int lit,int shade){
        g.fill(x+3,y,right-3,y+1,lit);g.fill(x+3,bottom-1,right-3,bottom,shade);
        g.fill(x,y+3,x+1,bottom-3,lit);g.fill(right-1,y+3,right,bottom-3,shade);
        for(int dx:new int[]{x+1,right-3})for(int dy:new int[]{y+1,bottom-3})g.fill(dx,dy,dx+2,dy+2,lit);
    }
    private int block(GuiGraphics g,String message,int x,int y,int max,int color){
        for(var line:font.split(Component.literal(message),max)){
            if(y>height-29)break;
            g.drawString(font,line,x,y,color,false);y+=10;
        }
        return y;
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt){}
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        seconds=(System.nanoTime()-opened)/1_000_000_000.0;
        GodoneOriginArt.hall(g,width,height,seconds,mx,my);
        int center=width/2;
        int headingY=Math.max(4,rowY-34);
        g.pose().pushPose();g.pose().translate(center,headingY,0);g.pose().scale(1.5f,1.5f,1);
        g.drawCenteredString(font,"选择信仰",0,0,CREAM);g.pose().popPose();
        g.drawCenteredString(font,"出 生 誓 约",center,headingY+16,MUTED);
        g.fill(left,headingY+20,center-33,headingY+21,0xff8f6851);
        g.fill(center+33,headingY+20,left+W,headingY+21,0xff8f6851);
        diamond(g,left+4,headingY+20,0xffc29969);diamond(g,left+W-5,headingY+20,0xffc29969);
        int panelEnd=height-28, titleX=left+18;
        g.fill(left+2,infoY+2,left+W+2,panelEnd+2,0x900a070e);
        g.fillGradient(left,infoY,left+W,panelEnd,0xff332224,0xff201920);
        frame(g,left+1,infoY+1,left+W-1,panelEnd-1,0xffaa8059,0xff65483d);
        int py=infoY+7,usable=Math.max(35,W-35);
        if(picked==null){
            g.drawString(font,"选择开局阵营",titleX,py,CREAM,false);
            block(g,"点击上方卡牌，查看阵营背景、出生地点和复活规则。",titleX,py+12,usable,INK);
        }else{
            g.drawString(font,picked.name,titleX,py,picked.tone,false);
            py=block(g,picked.story,titleX,py+12,usable,INK)+2;
            var lines=switch(picked.kind){
                case EXISTING->"身份：普通平民    出生：主世界所属阵营    复活：同一间房";
                case RISING,WILD->"出生：领地外野地    复活：野外起点";
                case GODLESS->"出生：领地外野地    极限模式：死亡后无法复活";
            };
            block(g,lines,titleX,py,usable,picked.kind==GodoneOrigin.Kind.GODLESS?0xffff8f80:picked.tone);
        }
        if(!fault.isEmpty())g.drawCenteredString(font,fault,width/2,panelEnd-10,0xffffa59a);
        super.render(g,mx,my,dt);
    }
}

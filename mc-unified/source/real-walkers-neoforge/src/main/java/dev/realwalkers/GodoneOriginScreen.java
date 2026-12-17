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
    private static final int CREAM=0xffefdfb4,INK=0xffe9ece0,MUTED=0xffafbec2;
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
        W=Math.min(610,width-20);left=(width-W)/2;
        cardW=Math.max(16,(W-7*4)/8);cardH=Math.max(45,Math.min(Math.round(cardW*1.85f),height-108));
        rowY=Math.max(35,(height-cardH-88)/2);infoY=rowY+cardH+11;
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
            int tone=card==null?CREAM:card.tone,edge=on||hover?tone:0xff637771;
            g.fill(x+1,y+3,x+w+1,y+h+4,0x8d02080d);
            if(card!=null){
                float targetX=isHovered()?-16*net.minecraft.util.Mth.clamp((my-(y+h*.5f))/(h*.5f),-1,1):0;
                float targetY=isHovered()?22*net.minecraft.util.Mth.clamp((mx-(x+w*.5f))/(w*.5f),-1,1):0;
                tiltX+=(targetX-tiltX)*.22f;tiltY+=(targetY-tiltY)*.22f;
                lift+=((hover?4:on?2:0)-lift)*.23f;
                g.pose().pushPose();
                g.pose().translate(x+w*.5,y+h*.5-lift,12);
                g.pose().mulPose(Axis.XP.rotationDegrees(tiltX));
                g.pose().mulPose(Axis.YP.rotationDegrees(tiltY));
                g.pose().translate(-x-w*.5,-y-h*.5,0);
            }
            g.fill(x,y,x+w,y+h,0xff101720);
            if(card!=null)g.pose().translate(0,0,1.25);
            g.fill(x+1,y+1,x+w-1,y+h-1,card==null?(hover?0xff425457:0xff29383e):on?0xff354949:0xff26383f);
            if(card!=null)g.pose().translate(0,0,1.25);
            g.fill(x+2,y+1,x+w-2,y+2,edge);g.fill(x+2,y+h-2,x+w-2,y+h-1,0xff7e7a63);
            g.fill(x+1,y+2,x+2,y+h-2,0xff65736d);g.fill(x+w-2,y+2,x+w-1,y+h-2,0xff434e53);
            if(card!=null){
                int midX=x+w/2, midY=y+h/2-5;
                int med=Math.min(15,(w-7)/2);
                g.fill(midX-med,midY-16,midX+med,midY+16,0xff1c2a32);
                g.pose().translate(0,0,1.25);
                g.fill(midX-med+2,midY-17,midX+med-2,midY-16,edge);
                g.fill(midX-med+2,midY+16,midX+med-2,midY+17,0xff5b6966);
                g.fill(midX-3,y+8,midX+3,y+9,tone);g.fill(midX-1,y+6,midX+1,y+11,tone);
                g.pose().translate(0,0,1.25);
                g.flush();
                GodoneOriginArt.emblem(g,card.icon,midX,midY,tone);
                int ny=y+h-15;
                g.fill(x+6,ny-4,x+w-6,ny-3,0xff788071);
                var title=font.plainSubstrByWidth(card.name,w-6);
                g.drawCenteredString(font,title,midX,ny,on?0xffffeed3:tone);
                if(on)g.fill(midX-2,y+h-5,midX+2,y+h-3,tone);
                g.pose().popPose();
            }else g.drawCenteredString(font,getMessage(),x+w/2,y+(h-8)/2,active?tone:0xff78838c);
        }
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
        g.fill(0,0,width,32,0xe9121e25);g.fill(left,28,left+W,29,0xffb69d71);
        g.drawString(font,"GODONE / 出生誓约",left,7,CREAM,false);
        g.drawString(font,"从左到右选一份契约，再创建世界",left,17,MUTED,false);
        int panelEnd=height-28, titleX=left+10;
        g.fill(left,infoY,left+W,panelEnd,0xf51b2b34);
        g.fill(left,infoY,left+W,infoY+1,0xffa39676);
        int py=infoY+6,usable=Math.max(35,W-22);
        if(picked==null){
            g.drawString(font,"选择开局阵营",titleX,py,CREAM,false);
            block(g,"选中一张卡，会显示阵营、出生位置和复活规则。",titleX,py+12,usable,INK);
        }else{
            g.drawString(font,picked.name,titleX,py,picked.tone,false);
            py=block(g,picked.story,titleX,py+12,usable,INK)+2;
            var lines=switch(picked.kind){
                case EXISTING->"出生：神域城镇的空屋    复活：同一间屋";
                case RISING,WILD->"出生：领地外野地    复活：野外起点";
                case GODLESS->"出生：领地外野地    极限模式：死亡后无法复活";
            };
            block(g,lines,titleX,py,usable,picked.kind==GodoneOrigin.Kind.GODLESS?0xffff8f80:picked.tone);
        }
        if(!fault.isEmpty())g.drawCenteredString(font,fault,width/2,panelEnd-10,0xffffa59a);
        super.render(g,mx,my,dt);
    }
}

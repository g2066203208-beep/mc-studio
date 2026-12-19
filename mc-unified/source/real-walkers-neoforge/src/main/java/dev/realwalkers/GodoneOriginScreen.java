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
            addRenderableWidget(new PixelButton(rowX+i*(cardW+4),rowY,cardW,cardH,c.name,c,()->{picked=c;refreshConfirm();}));
        }
        addRenderableWidget(new PixelButton(left,height-22,71,17,"返回设置",null,this::onClose));
        confirm=addRenderableWidget(new PixelButton(left+W-87,height-22,87,17,"确认开局",null,()->{
            if(picked==null)return;
            if(GodoneOrigin.supportsBackground(picked.kind,picked.id)&&minecraft!=null){
                minecraft.setScreen(new BackgroundScreen(picked));
            }else chooseLineage(GodoneOrigin.choose(picked.kind,picked.id),this);
        }));
        refreshConfirm();
    }
    private void refreshConfirm(){
        if(confirm==null)return;
        confirm.active=picked!=null;
        confirm.setMessage(Component.literal(picked!=null&&GodoneOrigin.supportsBackground(picked.kind,picked.id)?"选择出身":"确认开局"));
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
    private void chooseLineage(GodoneOrigin.Choice choice,Screen previous){
        if(choice.kind()==GodoneOrigin.Kind.RISING){
            submit.accept(choice.withLineage(CharacterLineage.OUTWORLDER));
        }else if(choice.kind()==GodoneOrigin.Kind.EXISTING&&choice.god().equals("angel")){
            submit.accept(choice);
        }else if(minecraft!=null){
            minecraft.setScreen(new LineageScreen(previous,choice,submit));
        }
    }
    static final class LineageScreen extends Screen{
        private final Screen back;
        private final GodoneOrigin.Choice draft;
        private final Consumer<GodoneOrigin.Choice> submit;
        private CharacterLineage selected=CharacterLineage.UNSET;
        private static final int PAGE_SIZE=15;
        private static final List<CharacterLineage> CATALOG=java.util.Arrays.stream(CharacterLineage.values())
            .filter(v->v!=CharacterLineage.OUTWORLDER).toList();
        private int page;
        private int pages(){return (CATALOG.size()+PAGE_SIZE-1)/PAGE_SIZE;}
        private void turn(int delta){page=Math.clamp(page+delta,0,pages()-1);rebuildWidgets();}
        private final long opened=System.nanoTime();
        LineageScreen(Screen back,GodoneOrigin.Choice draft,Consumer<GodoneOrigin.Choice> submit){
            super(Component.literal("Godone · 选择种族"));
            this.back=back;this.draft=draft;this.submit=submit;
        }
        @Override protected void init(){
            int panel=Math.min(480,width-16), x=(width-panel)/2, columns=5, gap=3;
            int w=(panel-(columns-1)*gap)/columns, h=Math.clamp((height-61)/3,14,31);
            int y=Math.max(24,(height-3*h-2*gap)/2-4), i=0;
            for(var v:CATALOG.subList(page*PAGE_SIZE,Math.min(CATALOG.size(),(page+1)*PAGE_SIZE))){
                var button=new Pixel(x+(i%columns)*(w+gap),y+(i/columns)*(h+gap),w,h,
                   v==CharacterLineage.UNSET?"保持原样":v.title(),v,()->selected=v);
                addRenderableWidget(button);i++;
            }
            int bottom=height-21, w2=Math.clamp((panel-62)/4,29,82), mid=width/2;
            var prev=addRenderableWidget(new Pixel(mid-27-w2,bottom,w2,16,"上一页",null,()->turn(-1)));
            var next=addRenderableWidget(new Pixel(mid+27,bottom,w2,16,"下一页",null,()->turn(1)));
            prev.active=page>0;next.active=page+1<pages();
            addRenderableWidget(new Pixel(x,bottom,w2,16,"返回",null,this::onClose));
            addRenderableWidget(new Pixel(x+panel-w2,bottom,w2,16,"确认开局",null,
                ()->submit.accept(draft.withLineage(selected))));
        }
        @Override public void onClose(){if(minecraft!=null)minecraft.setScreen(back);}
        @Override public void renderBackground(GuiGraphics g,int x,int y,float f){}
        @Override public void render(GuiGraphics g,int x,int y,float t){
            GodoneOriginArt.hall(g,width,height,(System.nanoTime()-opened)/1e9,x,y);
            g.drawCenteredString(font,"选择种族",width/2,5,CREAM);
            g.drawCenteredString(font,"种族不改信仰 · "+(selected==CharacterLineage.UNSET?"保持原样":selected.title()),width/2,17,MUTED);
            g.drawCenteredString(font,(page+1)+"/"+pages(),width/2,height-17,MUTED);
            super.render(g,x,y,t);
        }
        private final class Pixel extends AbstractButton{
            private final CharacterLineage value;private final Runnable press;
            Pixel(int x,int y,int w,int h,String label,CharacterLineage value,Runnable press){
                super(x,y,w,h,Component.literal(label));this.value=value;this.press=press;
            }
            @Override public void onPress(){press.run();}
            @Override protected void updateWidgetNarration(NarrationElementOutput o){defaultButtonNarrationText(o);}
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float dt){
                int x=getX(),y=getY(),w=getWidth(),h=getHeight();
                boolean on=value==selected;
                g.fillGradient(x,y,x+w,y+h,on?0xff67432e:0xff372831,0xff231a22);
                frame(g,x,y,x+w,y+h,on?0xffefd09a:isHoveredOrFocused()?0xffc7a274:0xff805c48,0xff654a39);
                g.drawCenteredString(font,font.plainSubstrByWidth(getMessage().getString(),w-4),x+w/2,y+(h-8)/2,active?CREAM:MUTED);
            }
        }
    }
    private record OriginOption(GodoneOrigin.Background key,String label,String icon,int tint,String story){}
    private final class BackgroundScreen extends Screen {
        private final Card faith;
        private final List<OriginOption> options;
        private OriginOption selected;
        private BackgroundButton accept,sizeToggle;
        private GodoneOrigin.BodySize bodySize=GodoneOrigin.BodySize.STANDARD;
        private int detailY,panelX,panelW;
        private final long entered=System.nanoTime();
        BackgroundScreen(Card faith){
            super(Component.literal("Godone · 选择出身"));
            this.faith=faith;
            options=List.of(
                new OriginOption(GodoneOrigin.Background.DEFAULT,"原有开局",faith.icon,faith.tone,"按所属阵营的原有故事开局。"),
                new OriginOption(GodoneOrigin.Background.FARM,"农夫家庭","minecraft:wheat",0xffdfc27c,"清晨，老爸在床边叫醒你，带你去田里干活。"),
                new OriginOption(GodoneOrigin.Background.ORPHANAGE,"教堂孤儿院","minecraft:candle",0xffddd4a9,"在教堂的集体寝室醒来，由照看你的修女领你开始一天。"),
                new OriginOption(GodoneOrigin.Background.SEWER,"地下水道流民","minecraft:lantern",0xff98b8a2,"从排水渠的临时铺位起身，跟着同住的流民去找值夜人。"),
                new OriginOption(GodoneOrigin.Background.NOBLE,"贵族家庭","minecraft:book",0xffd5b589,"在家族宅邸醒来，跟管家前往会客厅见家主。"),
                new OriginOption(GodoneOrigin.Background.APPRENTICE,"工坊学徒","minecraft:smithing_table",0xffeabf8f,"在工坊旁醒来，师傅交给你第一件活，先学会照看工具。"),
                new OriginOption(GodoneOrigin.Background.MERCHANT,"商贩家庭","minecraft:emerald",0xffb2d5a0,"住在铺面后屋，清点货箱，再跟家人去市集开张。"),
                new OriginOption(GodoneOrigin.Background.GUARD,"守卫新兵","minecraft:shield",0xffb5c9db,"从守卫寝室起身，到值岗处向队长报到。"),
                new OriginOption(GodoneOrigin.Background.COURIER,"驿站信使","minecraft:writable_book",0xffefd096,"在驿站醒来，拿上第一封信，跟着指引走完送信路线。"),
                new OriginOption(GodoneOrigin.Background.HEALER,"诊所学徒","minecraft:potion",0xffd8b9d0,"从诊所的住处起身，随医师清点药箱，准备接诊。"),
                new OriginOption(GodoneOrigin.Background.TRAVELER,"异乡旅人","minecraft:compass",0xffb4cee3,"在旅舍醒来，向店主问路，第一次出门认识这座城。")
            );
        }
        @Override protected void init(){
            panelW=Math.min(width-18,550);panelX=(width-panelW)/2;
            int columns=6, rows=2, gap=width<300?3:5;
            int itemW=(panelW-(columns-1)*gap)/columns;
            int top=height>=205?41:height>=130?30:27, detail=height>=165?28:0;
            int itemH=Math.clamp((height-top-49-detail-gap)/rows,20,63);
            for(int i=0;i<options.size();i++){
                var option=options.get(i);
                int row=i/columns, rowSize=Math.min(columns,options.size()-row*columns);
                int rowX=(width-rowSize*itemW-(rowSize-1)*gap)/2;
                addRenderableWidget(new BackgroundButton(rowX+i%columns*(itemW+gap),top+row*(itemH+gap),
                    itemW,itemH,option.label,option,()->{
                        selected=option;
                        refreshChoices();
                    }));
            }
            int sizeY=top+rows*itemH+gap+4;
            int sizeW=Math.min(122,panelW);
            sizeToggle=addRenderableWidget(new BackgroundButton((width-sizeW)/2,sizeY,sizeW,15,"体型：标准",null,()->{
                bodySize=bodySize==GodoneOrigin.BodySize.STANDARD?GodoneOrigin.BodySize.CHILD:GodoneOrigin.BodySize.STANDARD;
                refreshChoices();
            }));
            detailY=sizeY+19;
            int buttonW=Math.min(87,(panelW-6)/2);
            addRenderableWidget(new BackgroundButton(panelX,height-22,buttonW,17,"返回信仰",null,this::onClose));
            accept=addRenderableWidget(new BackgroundButton(panelX+panelW-buttonW,height-22,buttonW,17,"确认开局",null,()->{
                if(selected!=null)chooseLineage(GodoneOrigin.choose(faith.kind,faith.id,selected.key,canSetSize()?bodySize:GodoneOrigin.BodySize.STANDARD),this);
            }));
            refreshChoices();
        }
        private boolean canSetSize(){return selected!=null&&GodoneOrigin.supportsBodySize(faith.kind,faith.id,selected.key);}
        private void refreshChoices(){
            accept.active=selected!=null;
            sizeToggle.active=canSetSize();
            sizeToggle.setMessage(Component.literal("体型："+(canSetSize()&&bodySize==GodoneOrigin.BodySize.CHILD?"儿童":"标准")));
        }
        @Override public void onClose(){if(minecraft!=null)minecraft.setScreen(GodoneOriginScreen.this);}
        @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt){}
        @Override public void render(GuiGraphics g,int mx,int my,float dt){
            GodoneOriginArt.hall(g,width,height,(System.nanoTime()-entered)/1_000_000_000.0,mx,my);
            g.drawCenteredString(font,"选择出身",width/2,height>=205?12:6,CREAM);
            g.drawCenteredString(font,"已选信仰 · "+faith.name,width/2,height>=205?27:18,faith.tone);
            if(detailY+10<height-23){
                int bottom=height-27;
                g.fill(panelX,detailY,panelX+panelW,bottom,0xe92c2024);
                frame(g,panelX,detailY,panelX+panelW,bottom,0xffaa8059,0xff65483d);
                String story=selected==null?"选择一个出身，信仰不会改变。":selected.story;
                int y=detailY+5;
                for(var line:font.split(Component.literal(story),panelW-18)){
                    if(y+8>=bottom)break;
                    g.drawString(font,line,panelX+9,y,selected==null?MUTED:INK,false);y+=10;
                }
            }
            super.render(g,mx,my,dt);
        }
        private final class BackgroundButton extends AbstractButton {
            private final OriginOption option;
            private final Runnable press;
            BackgroundButton(int x,int y,int w,int h,String title,OriginOption option,Runnable press){
                super(x,y,w,h,Component.literal(title));this.option=option;this.press=press;
            }
            @Override public void onPress(){press.run();}
            @Override protected void updateWidgetNarration(NarrationElementOutput output){defaultButtonNarrationText(output);}
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float dt){
                int x=getX(),y=getY(),w=getWidth(),h=getHeight(),middle=x+w/2;
                boolean chosen=option!=null&&selected==option, hover=active&&isHoveredOrFocused();
                int border=chosen?0xfff1c878:hover?0xffcca573:0xff86644f;
                g.fill(x+1,y+2,x+w+1,y+h+3,0xa002080d);
                g.fill(x,y,x+w,y+h,0xff130e14);
                g.fillGradient(x+1,y+1,x+w-1,y+h-1,chosen||hover?0xff5b3d30:0xff3b2b2d,0xff211820);
                frame(g,x+1,y+1,x+w-1,y+h-1,border,0xff5d453b);
                int textColor=!active?0xff78838c:chosen&&option!=null?option.tint:CREAM;
                if(option==null){
                    g.drawCenteredString(font,font.plainSubstrByWidth(getMessage().getString(),w-4),middle,y+(h-8)/2,textColor);
                    return;
                }
                var lines=font.split(getMessage(),Math.max(12,w-6));
                int lineGap=8, textHeight=lines.size()*lineGap;
                boolean emblem=h>=textHeight+30&&w>=24;
                if(emblem){
                    int midY=y+(h-textHeight-4)/2;
                    diamond(g,middle,y+6,chosen?option.tint:0xff92705c);
                    g.flush();
                    GodoneOriginArt.emblem(g,option.icon,middle,midY,option.tint);
                }
                int labelY=emblem?y+h-textHeight-4:y+Math.max(2,(h-textHeight)/2);
                g.pose().pushPose();
                g.pose().translate(middle,labelY,0);
                float scale=Math.min(1f,(h-4f)/Math.max(lineGap,textHeight));
                g.pose().scale(scale,scale,1);
                int ly=0;
                for(var line:lines){g.drawString(font,line,-font.width(line)/2,ly,textColor,false);ly+=lineGap;}
                g.pose().popPose();
            }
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
                case EXISTING->GodoneOrigin.supportsBackground(picked.kind,picked.id)?"选定信仰后，再选择家庭或出生地。两项独立设置。":"天使保留原有天界开局，无需选择出身。";
                case RISING,WILD->"出生：领地外野地    复活：野外起点";
                case GODLESS->"出生：领地外野地    极限模式：死亡后无法复活";
            };
            block(g,lines,titleX,py,usable,picked.kind==GodoneOrigin.Kind.GODLESS?0xffff8f80:picked.tone);
        }
        if(!fault.isEmpty())g.drawCenteredString(font,fault,width/2,panelEnd-10,0xffffa59a);
        super.render(g,mx,my,dt);
    }
}

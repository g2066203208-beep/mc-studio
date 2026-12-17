package dev.realwalkers;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Pixel-framed, native item icons; no generated imitation of Minecraft's country symbols. */
public final class GodoneOriginScreen extends Screen {
    private record Card(GodoneOrigin.Kind kind,String id,String name,String icon,int tone,String story){}
    private static final int CREAM=0xffeadcb8,INK=0xffe5e9e5,MUTED=0xff9facbb;
    private final Screen back;
    private final Consumer<GodoneOrigin.Choice> submit;
    private final List<Card> cards;
    private final String fault;
    private Card picked;
    private final long opened=System.nanoTime();
    private double seconds;
    private static final int[] STAR_X={61,131,219,302,401,487,331,260,110,250,391,19,453,215,315,76};
    private int left,top,W,catalogueW,infoX,infoW,cardW,cardH,innerBot;
    private PixelButton confirm;
    public GodoneOriginScreen(Screen back,Consumer<GodoneOrigin.Choice> submit){this(back,submit,"");}
    public GodoneOriginScreen(Screen back,Consumer<GodoneOrigin.Choice> submit,String fault){
        super(Component.literal("Godone · 出生誓约"));
        this.back=back;this.submit=submit;this.fault=fault;var list=new ArrayList<Card>();
        for(var d:GodoneOrigin.catalogue())list.add(new Card(GodoneOrigin.Kind.EXISTING,d.id(),d.name(),d.icon(),d.color(),d.lore()));
        list.add(new Card(GodoneOrigin.Kind.RISING,"","无名神","minecraft:air",0xffd7c4f3,""));
        list.add(new Card(GodoneOrigin.Kind.GODLESS,"","无神","minecraft:dead_bush",0xfff29984,"没有神明庇护。以原版极限模式开局，死后只能旁观。"));
        cards=List.copyOf(list);
    }
    private static ItemStack stack(String id){
        var resource=ResourceLocation.parse(id);
        var item=BuiltInRegistries.ITEM.getOptional(resource).orElseGet(()->BuiltInRegistries.ITEM
            .get(ResourceLocation.fromNamespaceAndPath("minecraft","piston")));
        return new ItemStack(item);
    }
    @Override protected void init(){
        W=Math.min(510,width-24);left=(width-W)/2;top=9;innerBot=height-33;
        catalogueW=Math.max(132,W*62/100);infoX=left+catalogueW+11;infoW=W-catalogueW-11;
        cardW=(catalogueW-10)/3;cardH=Math.min(55,Math.max(31,(innerBot-top-51)/3));
        for(int i=0;i<cards.size();i++){
            var c=cards.get(i);
            int tileW=i<6?cardW:(catalogueW-10)/2;
            int x=left+4+(i<6?i%3:i-6)*(tileW+3),y=top+34+i/3*(cardH+4);
            addRenderableWidget(new PixelButton(x,y,tileW,cardH,c.name,c,()->{picked=c;if(confirm!=null)confirm.active=true;}));
        }
        addRenderableWidget(new PixelButton(left,height-26,61,18,"返回设置",null,this::onClose));
        confirm=addRenderableWidget(new PixelButton(left+W-92,height-26,92,18,"确认开局",null,()->{
            if(picked!=null)submit.accept(GodoneOrigin.choose(picked.kind,picked.id));
        }));
        confirm.active=picked!=null;
    }
    @Override public void onClose(){if(minecraft!=null)minecraft.setScreen(back);}
    private final class PixelButton extends AbstractButton{
        private final Card card;private final Runnable run;
        private final ItemStack graphic;
        PixelButton(int x,int y,int w,int h,String label,Card c,Runnable run){
            super(x,y,w,h,Component.literal(label));card=c;this.run=run;graphic=c==null?ItemStack.EMPTY:stack(c.icon);
        }
        @Override public void onPress(){run.run();}
        @Override protected void updateWidgetNarration(NarrationElementOutput o){defaultButtonNarrationText(o);}
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float dt){
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            boolean on=card!=null&&picked==card;
            int tone=card==null?CREAM:card.tone;
            int edge=on||isHoveredOrFocused()?tone:0xff465361;
            g.fill(x,y,x+w,y+h,0xff101721);
            g.fill(x+1,y+1,x+w-1,y+h-1,on?0xff313b46:isHoveredOrFocused()?0xff273444:0xff1e2937);
            g.fill(x+3,y+1,x+w-3,y+2,edge);g.fill(x+3,y+h-2,x+w-3,y+h-1,0xff3c4a57);
            g.fill(x+1,y+3,x+2,y+h-3,edge);g.fill(x+w-2,y+3,x+w-1,y+h-3,0xff3c4a57);
            if(card!=null){
                int iy=y+Math.max(2,(h-33)/2)+(int)Math.round(Math.sin(seconds*2.1+x*.12)*(on?2:1));
                if(card.kind==GodoneOrigin.Kind.RISING){
                    g.pose().pushPose();g.pose().translate(x+w*.5,iy-1,0);g.pose().scale(2.1f,2.1f,1);
                    g.drawCenteredString(font,"?",0,0,tone);g.pose().popPose();
                }else{
                    g.renderItem(graphic,x+(w-16)/2,iy);
                    if(on||isHoveredOrFocused())for(int i=0;i<5;i++){
                        double orbit=seconds*(1.1+i*.1)+i*1.256;
                        int sx=x+w/2+(int)Math.round(Math.cos(orbit)*Math.min(13,w/3));
                        int sy=iy+7+(int)Math.round(Math.sin(orbit)*6);
                        g.fill(sx,sy,sx+1+(i==0?1:0),sy+1,i%2==0?tone:0xffa7b4be);
                    }
                }
                g.drawCenteredString(font,getMessage(),x+w/2,y+h-11,on?0xffffffff:tone);
            }else g.drawCenteredString(font,getMessage(),x+w/2,y+(h-8)/2,active?tone:0xff78838c);
        }
    }
    private int block(GuiGraphics g,String message,int x,int y,int max,int color){
        for(var line:font.split(Component.literal(message),max)){
            if(y>innerBot-9)break;
            g.drawString(font,line,x,y,color,false);y+=11;
        }
        return y;
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt){}
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        g.fillGradient(0,0,width,height,0xff0a1220,0xff172739);
        seconds=(System.nanoTime()-opened)/1_000_000_000.0;
        int y=top+4;
        for(int i=0;i<STAR_X.length;i++){
            int x=(STAR_X[i]+(int)(seconds*(i%2==0?5:8)))%Math.max(1,width);
            int sy=Math.floorMod((19+i*37)-(int)(seconds*(3+i%3)),Math.max(1,height));
            int alpha=(int)(90+55*Math.sin(seconds*2.1+i));
            int tone=i%4==0?0xead7ad:0x89afc4;
            g.fill(x,sy,x+1+(i%5==0?1:0),sy+1,(alpha<<24)|tone);
        }
        g.fill(left-6,top-3,left+W+6,height-5,0xff101b29);
        g.fill(left-4,top-1,left+W+4,top+1,0xffb79e72);
        g.fill(left-4,height-8,left+W+4,height-6,0xffb79e72);
        g.fill(infoX-2,top+30,left+W,innerBot,0xff233042);
        g.fill(infoX,top+31,left+W-1,innerBot-1,0xff172432);
        g.drawString(font,"GODONE  /  出生誓约",left,y,CREAM,false);
        g.drawString(font,"选定阵营后，才开始创建世界",left,y+12,MUTED,false);
        int titleX=infoX+7;int usable=Math.max(24,infoW-15);int py=top+38;
        if(picked==null){
            py=block(g,"你的开局",titleX,py,usable,CREAM)+5;
            block(g,"选一个阵营，查看神明简介、出生地和死亡规则。",titleX,py,usable,INK);
        }else if(picked.kind==GodoneOrigin.Kind.RISING){
            g.drawCenteredString(font,"无名神",infoX+infoW/2,py,picked.tone);
            g.pose().pushPose();g.pose().translate(infoX+infoW*.5,py+26+Math.sin(seconds*1.8)*2,0);g.pose().scale(3.2f,3.2f,1);
            g.drawCenteredString(font,"?",0,0,picked.tone);g.pose().popPose();
            block(g,"位置不明。似乎是刚刚诞生的神，尚未拥有神域。起步落在野外。",titleX,py+61,usable,INK);
        }else{
            g.renderItem(stack(picked.icon),titleX,py-2);
            g.drawString(font,picked.name,titleX+21,py+2,picked.tone,false);py+=22;
            py=block(g,picked.story,titleX,py,usable,INK)+5;
            var origin=switch(picked.kind){
                case EXISTING->"出生 · 神域城镇的空屋\n复活 · 同一间屋";
                case RISING->"出生 · 领地外野地\n复活 · 野外起点";
                case WILD->"出生 · 领地外野地\n复活 · 野外起点";
                case GODLESS->"出生 · 领地外野地\n极限模式 · 死亡后无法复活";
            };
            block(g,origin,titleX,py,usable,picked.kind==GodoneOrigin.Kind.GODLESS?0xffff8f80:picked.tone);
        }
        if(!fault.isEmpty())g.drawCenteredString(font,Component.literal(fault).withStyle(ChatFormatting.RED),width/2,innerBot-10,0xffffa59a);
        super.render(g,mx,my,dt);
    }
}

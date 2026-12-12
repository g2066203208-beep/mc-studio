package dev.realwalkers.arcane;

import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** The game's native player renderer, not a screen-space drawing of hands. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.GAME)
public final class ArcaneClient {
    private static int element=0,rune=0,castTicks=0;
    private static boolean rendered;
    private static final int TOTAL=ArcaneRules.CHARGE_TICKS+ArcaneRules.RECOVERY_TICKS;
    private static final String[][] ELEMENT_PIXELS={
        {"0001000","0011000","0011100","0111110","0111110","0111110","0011100"},
        {"0001000","0011100","0011100","0111110","1111111","1111111","0111110"},
        {"0011110","0100001","0000110","1111000","0000110","0100001","0011110"},
        {"0001000","0011100","0111110","1111111","1101011","1111111","0111110"},
        {"0001000","0001000","0011100","1111111","0011100","0001000","0001000"},
        {"0011110","0110000","1100000","1100000","1100000","0110001","0011110"}
    };
    private static final String[][] RUNE_PIXELS={
        {"0001111","0000011","0000101","0001000","0010000","0100000","1000000"},
        {"1111111","1000001","1000001","1000001","0100010","0010100","0001000"},
        {"0011100","0100010","0100110","0001000","0110010","0100010","0011100"},
        {"0011100","0100010","1000001","1001001","1000001","0100010","0011100"},
        {"1001001","0101010","0011100","1111111","0011100","0101010","1001001"}
    };
    private static boolean ready(){
        var m=Minecraft.getInstance();return m.player!=null&&m.player.isCreative()&&ArcaneCasting.clientStatus.enabled()&&m.player.getMainHandItem().isEmpty()&&m.player.getOffhandItem().isEmpty();
    }
    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered event){
        var m=Minecraft.getInstance();
        if(!ready()||m.screen!=null||(!event.isAttack()&&!event.isUseItem()))return;
        event.setCanceled(true);event.setSwingHand(false);
        if(event.getHand()!=InteractionHand.MAIN_HAND)return;
        if(event.isUseItem()){
            if(castTicks==0)m.setScreen(new Selector());
        } else if(castTicks==0&&ArcaneCasting.clientStatus.cooldown()==0&&ArcaneCasting.clientStatus.mana()>=ArcaneRules.select(element,rune).cost()){
            PacketDistributor.sendToServer(new ArcaneCasting.Cast(element,rune));
            castTicks=TOTAL;rendered=false;
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var m=Minecraft.getInstance();
        if(m.player==null){castTicks=0;ArcaneCasting.clientStatus=new ArcaneCasting.Status(false,0,0);return;}
        if(!ready()){castTicks=0;return;}
        if(castTicks>0)castTicks--;
    }
    private static float smooth(float x){x=Math.max(0,Math.min(1,x));return x*x*(3-2*x);}
    @SubscribeEvent public static void hand(RenderHandEvent e){
        var m=Minecraft.getInstance();
        if(!ready()||castTicks==0||m.player.isInvisible()||!e.getItemStack().isEmpty())return;
        if(!(m.getEntityRenderDispatcher().getRenderer(m.player) instanceof PlayerRenderer renderer))return;
        e.setCanceled(true);
        if(e.getHand()!=InteractionHand.MAIN_HAND)return;
        float t=TOTAL-castTicks+e.getPartialTick();
        float raise=smooth(t/5f)*(1-smooth((t-17)/7f));
        float push=smooth((t-10)/3f)*(1-smooth((t-14)/6f));
        float gather=(float)Math.sin(Math.min(1,t/12)*Math.PI)*.04f;
        // Both original player arms, skin and sleeves; separate arm poses, no extra body model.
        for(HumanoidArm side:HumanoidArm.values()){
            float sign=side==HumanoidArm.RIGHT?1:-1;
            boolean primary=side==m.player.getMainArm();
            var p=e.getPoseStack();p.pushPose();
            p.translate(sign*(.48-.18*raise+(primary?0:.05)), -.60+.30*raise+(primary?.08*push:0), -.56-(primary?.23*push:0));
            p.mulPose(Axis.ZP.rotationDegrees(sign*(9+17*raise)));
            p.mulPose(Axis.YP.rotationDegrees(sign*(12+12*raise)));
            p.mulPose(Axis.XP.rotationDegrees(-30-39*raise-(primary?16*push:0)));
            p.translate(sign*5f/16f,-2f/16f+gather,0);
            if(side==HumanoidArm.RIGHT)renderer.renderRightHand(p,e.getMultiBufferSource(),e.getPackedLight(),m.player);
            else renderer.renderLeftHand(p,e.getMultiBufferSource(),e.getPackedLight(),m.player);
            p.popPose();
        }
        if(!rendered){rendered=true;LogUtils.getLogger().info("ARCANE_NATIVE_HAND_RENDER both vanilla PlayerRenderer arms");}
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post e){
        if(!ready()||Minecraft.getInstance().screen!=null)return;
        var g=e.getGuiGraphics();var m=Minecraft.getInstance();var spell=ArcaneRules.select(element,rune);
        int x=g.guiWidth()/2,y=g.guiHeight()-52;
        g.fill(x-77,y-9,x+77,y+21,0xb0101720);
        g.fill(x-72,y+13,x+72,y+16,0xff293b47);
        g.fill(x-72,y+13,x-72+144*ArcaneCasting.clientStatus.mana()/100,y+16,0xff65c6d5);
        g.drawCenteredString(m.font,spell.name(),x,y-5,spell.element().color);
        if(castTicks>0){
            float p=1-castTicks/(float)TOTAL;
            g.fill(x-26,y-16,x+26,y-14,0xff34404a);g.fill(x-26,y-16,x-26+(int)(52*p),y-14,spell.element().color);
        }
        g.drawString(m.font,"MANA "+ArcaneCasting.clientStatus.mana(),x-72,y+5,0xffd1e6e7,false);
    }
    private static void glyph(GuiGraphics g,String[] bits,int x,int y,int c){
        for(int i=0;i<7;i++)for(int j=0;j<7;j++)if(bits[i].charAt(j)=='1')g.fill(x+j*2,y+i*2,x+j*2+2,y+i*2+2,c);
    }
    private static final class Selector extends Screen {
        int e=element,r=rune;
        // Unbounded relative travel; each axis is a periodic belt, never a bounded list.
        double elementPhase=element,runePhase=rune,lastX,lastY;
        boolean cursorReady=false;
        Selector(){super(Component.literal("奥术选择"));}
        @Override public boolean isPauseScreen(){return false;}
        private int step(){return Math.max(24,Math.min(38,Math.min((height-88)/6,(width-42)/5)));}
        private void recenter(){
            var w=Minecraft.getInstance().getWindow();
            lastX=width*.5;lastY=height*.5;cursorReady=true;
            GLFW.glfwSetCursorPos(w.getWindow(),lastX*w.getScreenWidth()/width,lastY*w.getScreenHeight()/height);
        }
        @Override protected void init(){recenter();}
        private static double wrap(double p,int n){return p-Math.floor(p/n)*n;}
        private void updateSelection(){
            int oldE=e,oldR=r;
            e=Math.floorMod((int)Math.floor(elementPhase+.5),6);
            r=Math.floorMod((int)Math.floor(runePhase+.5),5);
            if(oldE!=e||oldR!=r)LogUtils.getLogger().info("ARCANE_CROSS_MOVE element={} rune={}",ArcaneRules.Element.values()[e],ArcaneRules.Rune.values()[r]);
        }
        @Override public void mouseMoved(double mx,double my){
            if(!cursorReady){lastX=mx;lastY=my;cursorReady=true;return;}
            double dx=mx-lastX,dy=my-lastY;
            lastX=mx;lastY=my;
            runePhase=wrap(runePhase+dx/step(),5);
            elementPhase=wrap(elementPhase+dy/step(),6);
            updateSelection();
            // Recenter only near the screen boundary. The synthetic centered event
            // has zero delta because lastX/Y already refer to the new center.
            if(mx<32||mx>width-32||my<32||my>height-32)recenter();
        }
        private void tile(GuiGraphics g,int x,int y,String label,String[] bits,int color){
            int w=step()-5;
            g.fill(x-w/2,y-w/2,x+w/2,y+w/2,0xde0e1920);
            g.renderOutline(x-w/2,y-w/2,w,w,0xff477884);
            glyph(g,bits,x-7,y-10,color);
            g.drawCenteredString(font,label,x,y+6,0xffe4e9df);
        }
        @Override public void render(GuiGraphics g,int mx,int my,float dt){
            int x=width/2,y=height/2,s=step(),extent=2*s+s/2;
            g.fill(x-1,y-extent,x+1,y+extent,0xab74bdc3);
            g.fill(x-extent,y-1,x+extent,y+1,0xab74bdc3);
            // Repeat both ends beyond the clip boundary. Every tile travels with
            // its neighbours at identical speed and spacing, including wrap seams.
            g.enableScissor(x-s/2,y-extent,x+s/2,y+extent);
            int eb=(int)Math.floor(elementPhase);
            for(int k=eb-3;k<=eb+3;k++){
                int i=Math.floorMod(k,6),at=y+(int)Math.round((k-elementPhase)*s);
                var v=ArcaneRules.Element.values()[i];
                tile(g,x,at,v.label,ELEMENT_PIXELS[i],v.color);
            }
            g.disableScissor();
            g.enableScissor(x-extent,y-s/2,x+extent,y+s/2);
            int rb=(int)Math.floor(runePhase);
            for(int k=rb-3;k<=rb+3;k++){
                int i=Math.floorMod(k,5),at=x+(int)Math.round((k-runePhase)*s);
                var v=ArcaneRules.Rune.values()[i];
                tile(g,at,y,v.label,RUNE_PIXELS[i],0xffa4dce3);
            }
            g.disableScissor();
            // Fixed combination window; neither strip nor its center is dragged across the HUD.
            var spell=ArcaneRules.select(e,r);
            int half=Math.max(12,s/2-1);
            g.fill(x-half,y-half,x+half,y+half,0xff1b2b34);
            g.renderOutline(x-half,y-half,2*half,2*half,0xffdec082);
            glyph(g,ELEMENT_PIXELS[e],x-14,y-7,spell.element().color);
            glyph(g,RUNE_PIXELS[r],x+1,y-7,0xffe6f3e6);
            g.fill(x-105,13,x+105,41,0xbf101820);
            g.drawCenteredString(font,spell.name(),x,17,spell.element().color);
            g.drawCenteredString(font,"魔力 "+spell.cost()+"  ·  右键确认",x,28,0xffb7d5db);
            g.drawCenteredString(font,"上下循环元素 · 左右循环符文 · 左键施法",x,height-17,0xffe2e6df);
        }
        private void confirm(){element=e;rune=r;LogUtils.getLogger().info("ARCANE_SELECT element={} rune={}",ArcaneRules.Element.values()[e],ArcaneRules.Rune.values()[r]);onClose();}
        @Override public boolean mouseClicked(double mx,double my,int button){
            if(button==1){confirm();return true;}
            return button==0;
        }
        @Override public boolean keyPressed(int key,int scan,int mods){
            if(key==GLFW.GLFW_KEY_UP){elementPhase=wrap(e-1,6);updateSelection();return true;}
            if(key==GLFW.GLFW_KEY_DOWN){elementPhase=wrap(e+1,6);updateSelection();return true;}
            if(key==GLFW.GLFW_KEY_LEFT){runePhase=wrap(r-1,5);updateSelection();return true;}
            if(key==GLFW.GLFW_KEY_RIGHT){runePhase=wrap(r+1,5);updateSelection();return true;}
            if(key==GLFW.GLFW_KEY_ENTER){confirm();return true;}
            return super.keyPressed(key,scan,mods);
        }
    }
    private ArcaneClient(){}
}

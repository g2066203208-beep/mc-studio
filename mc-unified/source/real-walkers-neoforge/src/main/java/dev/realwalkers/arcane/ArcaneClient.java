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
        double crossX,crossY;
        Selector(){super(Component.literal("奥术选择"));}
        @Override public boolean isPauseScreen(){return false;}
        private int step(){return Math.max(24,Math.min(38,Math.min((height-88)/6,(width-42)/5)));}
        // Fixed coordinate on each selection axis, moving perpendicular coordinate.
        private int ey(int i){return height/2+Math.round((i-2.5f)*step());}
        private int rx(int i){return width/2+(i-2)*step();}
        private void snapToSelection(){crossX=rx(r);crossY=ey(e);}
        @Override protected void init(){
            snapToSelection();
            var w=Minecraft.getInstance().getWindow();
            GLFW.glfwSetCursorPos(w.getWindow(),crossX*w.getScreenWidth()/width,crossY*w.getScreenHeight()/height);
        }
        private void selectAt(double mx,double my){
            crossX=Math.max(rx(0),Math.min(rx(4),mx));
            crossY=Math.max(ey(0),Math.min(ey(5),my));
            int oldE=e,oldR=r;
            e=Math.max(0,Math.min(5,(int)Math.round((crossY-ey(0))/step())));
            r=Math.max(0,Math.min(4,(int)Math.round((crossX-rx(0))/step())));
            if(oldE!=e||oldR!=r)LogUtils.getLogger().info("ARCANE_CROSS_MOVE element={} rune={}",ArcaneRules.Element.values()[e],ArcaneRules.Rune.values()[r]);
        }
        @Override public void mouseMoved(double mx,double my){selectAt(mx,my);}
        private void tile(GuiGraphics g,int x,int y,String label,String[] bits,int color){
            int w=step()-4;
            g.fill(x-w/2,y-w/2,x+w/2,y+w/2,0xde0e1920);
            g.renderOutline(x-w/2,y-w/2,w,w,0xff477884);
            glyph(g,bits,x-7,y-10,color);
            g.drawCenteredString(font,label,x,y+6,0xffe4e9df);
        }
        @Override public void render(GuiGraphics g,int mx,int my,float dt){
            int x=(int)Math.round(crossX),y=(int)Math.round(crossY),s=step();
            // Entire horizontal strip follows Y; entire vertical strip follows X.
            g.fill(x-1,ey(0)-s/2,x+1,ey(5)+s/2,0xab74bdc3);
            g.fill(rx(0)-s/2,y-1,rx(4)+s/2,y+1,0xab74bdc3);
            for(int i=0;i<ArcaneRules.Element.values().length;i++){
                if(i==e)continue;
                var v=ArcaneRules.Element.values()[i];
                tile(g,x,ey(i),v.label,ELEMENT_PIXELS[i],v.color);
            }
            for(int i=0;i<ArcaneRules.Rune.values().length;i++){
                if(i==r)continue;
                var v=ArcaneRules.Rune.values()[i];
                tile(g,rx(i),y,v.label,RUNE_PIXELS[i],0xffa4dce3);
            }
            var spell=ArcaneRules.select(e,r);
            // The selected pair shares the crossing, never two competing center tiles.
            int half=Math.max(12,s/2-1);
            g.fill(x-half,y-half,x+half,y+half,0xf21b2b34);
            g.renderOutline(x-half,y-half,2*half,2*half,0xffdec082);
            glyph(g,ELEMENT_PIXELS[e],x-14,y-7,spell.element().color);
            glyph(g,RUNE_PIXELS[r],x+1,y-7,0xffe6f3e6);
            g.fill(width/2-105,13,width/2+105,41,0xbf101820);
            g.drawCenteredString(font,spell.name(),width/2,17,spell.element().color);
            g.drawCenteredString(font,"魔力 "+spell.cost()+"  ·  右键确认",width/2,28,0xffb7d5db);
            g.drawCenteredString(font,"鼠标上下选元素 · 左右选符文 · 左键施法",width/2,height-17,0xffe2e6df);
        }
        private void confirm(){element=e;rune=r;LogUtils.getLogger().info("ARCANE_SELECT element={} rune={}",ArcaneRules.Element.values()[e],ArcaneRules.Rune.values()[r]);onClose();}
        @Override public boolean mouseClicked(double mx,double my,int button){
            if(button==1||button==0){selectAt(mx,my);confirm();return true;}
            return false;
        }
        @Override public boolean keyPressed(int key,int scan,int mods){
            if(key==GLFW.GLFW_KEY_UP){e=Math.floorMod(e-1,6);snapToSelection();return true;}
            if(key==GLFW.GLFW_KEY_DOWN){e=(e+1)%6;snapToSelection();return true;}
            if(key==GLFW.GLFW_KEY_LEFT){r=Math.floorMod(r-1,5);snapToSelection();return true;}
            if(key==GLFW.GLFW_KEY_RIGHT){r=(r+1)%5;snapToSelection();return true;}
            if(key==GLFW.GLFW_KEY_ENTER){confirm();return true;}
            return super.keyPressed(key,scan,mods);
        }
    }
    private ArcaneClient(){}
}

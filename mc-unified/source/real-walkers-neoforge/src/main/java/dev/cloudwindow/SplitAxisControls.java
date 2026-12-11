package dev.cloudwindow;

import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

/** Non-pausing, client-side view control for the X0 test. No world edits or teleports. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class SplitAxisControls {
    private static final double LIMIT=8;
    private static final KeyMapping KEY=new KeyMapping("X=0 测试：接缝控制",GLFW.GLFW_KEY_F8,"Real Walkers");
    private static UUID session;
    private static double seamX;

    static double seamX(UUID active){
        if(!active.equals(session)){
            session=active;
            seamX=0;
        }
        return seamX;
    }
    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e){
        if(SplitAxisFlightQa.ENABLED&&!SplitAxisFlightQa.PHYSICAL)e.register(KEY);
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!SplitAxisFlightQa.ENABLED||SplitAxisFlightQa.PHYSICAL)return;
        var mc=Minecraft.getInstance();
        var active=SplitAxisFlightQa.client;
        if(active==null){
            session=null;
            seamX=0;
            if(mc.screen instanceof ControlScreen)mc.setScreen(null);
            return;
        }
        while(KEY.consumeClick()){
            if(mc.screen==null)mc.setScreen(new ControlScreen(active.session()));
        }
    }
    private static final class ControlScreen extends Screen {
        private final UUID active;
        private double initial;
        ControlScreen(UUID active){
            super(Component.literal("双世界接缝"));
            this.active=active;
            this.initial=seamX(active);
        }
        @Override protected void init(){
            int w=Math.min(252,width-20), x=(width-w)/2, y=height-62;
            addRenderableWidget(new AbstractSliderButton(x,y,w,20,Component.empty(),(initial+LIMIT)/(2*LIMIT)){
                {updateMessage();}
                @Override protected void updateMessage(){
                    setMessage(Component.literal(String.format(Locale.ROOT,"接缝 X = %+.2f 格",2*LIMIT*value-LIMIT)));
                }
                @Override protected void applyValue(){
                    seamX(ControlScreen.this.active);
                    initial=seamX=2*LIMIT*value-LIMIT;
                }
            });
            addRenderableWidget(Button.builder(Component.literal("归零"),b->{
                initial=seamX=0;
                rebuildWidgets();
            }).bounds(x,y+24,(w-6)/2,20).build());
            addRenderableWidget(Button.builder(Component.literal("继续飞行"),b->onClose())
                .bounds(x+(w+6)/2,y+24,(w-6)/2,20).build());
        }
        @Override public void renderBackground(GuiGraphics g,int mouseX,int mouseY,float partialTick){}
        @Override public boolean isPauseScreen(){return false;}
    }
    private SplitAxisControls(){}
}

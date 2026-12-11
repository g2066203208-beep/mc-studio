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
import net.neoforged.neoforge.client.event.InputEvent;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Non-pausing, client-side view control for the X0 test. No world edits or teleports. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class SplitAxisControls {
    private static final double LIMIT=8;
    private static final KeyMapping KEY=new KeyMapping("X=0 测试：接缝控制",GLFW.GLFW_KEY_F8,"Real Walkers");
    private static final KeyMapping OPEN_FACE=new KeyMapping("世界裂口：打开准星这一面",GLFW.GLFW_KEY_G,"Real Walkers");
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
        if(SplitAxisFlightQa.SIX_FACES)e.register(OPEN_FACE);
        if(SplitAxisFlightQa.ENABLED&&(!SplitAxisFlightQa.PHYSICAL||SplitAxisFlightQa.MUTABLE_PLANE))e.register(KEY);
    }
    @SubscribeEvent public static void attack(InputEvent.InteractionKeyMappingTriggered input){
        if(!SplitAxisFlightQa.SIX_FACES||input.isCanceled()||!input.isAttack())return;
        var m=Minecraft.getInstance();
        var view=SplitAxisFlightQa.client;
        if(view==null||view.faceMask()<0||m.screen!=null||m.player==null||m.level==null
            ||!angelgate.Gate.angel(m.player)||m.player.isSpectator())return;
        if(m.level.dimension()!=Level.OVERWORLD&&m.level.dimension()!=Level.NETHER)return;
        var eye=m.player.getEyePosition();
        var hit=PairedFaces.enter(SplitAxisFlightQa.cubeCenter(view.seamX(),view.sourceGround(),m.level.dimension()==Level.NETHER),
            NativeCloud.vec(eye),NativeCloud.vec(m.player.getLookAngle()),
            Math.min(6,m.player.blockInteractionRange()),PairedFaces.ALL);
        if(hit==null||(view.faceMask()&PairedFaces.bit(hit.face()))!=0)return;
        if(m.hitResult!=null&&m.hitResult.getType()!=HitResult.Type.MISS
            &&m.hitResult.getLocation().distanceTo(eye)<hit.time()-1.0e-4)return;
        input.setCanceled(true);
        PacketDistributor.sendToServer(new SplitAxisFlightQa.OpenFace(view.control()));
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(SplitAxisFlightQa.SIX_FACES){
            while(OPEN_FACE.consumeClick()){
                var view=SplitAxisFlightQa.client;
                if(view!=null&&view.faceMask()>=0&&Minecraft.getInstance().screen==null)
                    PacketDistributor.sendToServer(new SplitAxisFlightQa.OpenFace(view.control()));
            }
        }
        if(!SplitAxisFlightQa.ENABLED||SplitAxisFlightQa.PHYSICAL&&!SplitAxisFlightQa.MUTABLE_PLANE)return;
        var mc=Minecraft.getInstance();
        var active=SplitAxisFlightQa.client;
        if(active==null){
            session=null;
            seamX=0;
            if(mc.screen instanceof ControlScreen)mc.setScreen(null);
            return;
        }
        while(KEY.consumeClick()){
            if(mc.screen==null)mc.setScreen(new ControlScreen(active.session(),active.control(),active.seamX()));
        }
    }
    private static final class ControlScreen extends Screen {
        private final UUID active, control;
        private double initial;
        private int lastRequested;
        ControlScreen(UUID active,UUID control,int applied){
            super(Component.literal("双世界接缝"));
            this.active=active;
            this.control=control;
            this.initial=SplitAxisFlightQa.MUTABLE_PLANE?applied:seamX(active);
            this.lastRequested=applied;
        }
        private void request(int x){
            if(x==lastRequested)return;
            lastRequested=x;
            PacketDistributor.sendToServer(new SplitAxisFlightQa.ShiftPlane(control,x));
        }
        @Override protected void init(){
            int w=Math.min(252,width-20), x=(width-w)/2, y=height-62;
            addRenderableWidget(new AbstractSliderButton(x,y,w,20,Component.empty(),(initial+LIMIT)/(2*LIMIT)){
                {updateMessage();}
                @Override protected void updateMessage(){
                    double x=2*LIMIT*value-LIMIT;
                    setMessage(Component.literal(SplitAxisFlightQa.MUTABLE_PLANE
                         ?String.format(Locale.ROOT,"请求接缝 X = %+d",(int)Math.round(x))
                         :String.format(Locale.ROOT,"接缝 X = %+.2f 格",x)));
                }
                @Override protected void applyValue(){
                    if(SplitAxisFlightQa.MUTABLE_PLANE){
                        initial=Math.round(2*LIMIT*value-LIMIT);
                        request((int)initial);
                    }else{
                        seamX(ControlScreen.this.active);
                        initial=seamX=2*LIMIT*value-LIMIT;
                    }
                }
            });
            addRenderableWidget(Button.builder(Component.literal("归零"),b->{
                if(SplitAxisFlightQa.MUTABLE_PLANE){initial=0;request(0);}
                else initial=seamX=0;
                rebuildWidgets();
            }).bounds(x,y+24,(w-6)/2,20).build());
            addRenderableWidget(Button.builder(Component.literal("继续飞行"),b->onClose())
                .bounds(x+(w+6)/2,y+24,(w-6)/2,20).build());
        }
        @Override public void renderBackground(GuiGraphics g,int mouseX,int mouseY,float partialTick){}
        @Override public void render(GuiGraphics g,int mouseX,int mouseY,float tick){
            super.render(g,mouseX,mouseY,tick);
            var live=SplitAxisFlightQa.client;
            if(SplitAxisFlightQa.MUTABLE_PLANE&&live!=null){
                g.drawCenteredString(font,Component.literal("服务端已应用 X = "+live.seamX()),width/2,height-76,0xFFFFFF);
            }
        }
        @Override public boolean isPauseScreen(){return false;}
    }
    private SplitAxisControls(){}
}

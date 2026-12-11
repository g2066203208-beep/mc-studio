package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.realwalkers.aquaticorchestra.piano.PianoFish;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class TrumpetClient {
    private static int valves,band,lastNote=-1,lastAim=-1;
    private static boolean ready;
    private static float yaw,pitch;
    private static Object level,stack;
    private static Tone tone;
    private static TrumpetGuide guide;
    private static final double Z=2.65;
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.trumpetTrace");
    private static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,path);}
    private static boolean trumpet(ItemStack item){return BuiltInRegistries.ITEM.getKey(item.getItem()).equals(id("trumpet"));}
    private static boolean down(Minecraft m,int button){return GLFW.glfwGetMouseButton(m.getWindow().getWindow(),button)==GLFW.GLFW_PRESS;}
    private static boolean current(Minecraft m){
        return m.level!=null&&level==m.level&&m.player!=null&&m.player.isAlive()&&!m.player.isSpectator()
            && m.player.getMainHandItem()==stack&&trumpet(m.player.getMainHandItem());
    }
    private static int selected(Minecraft m){
        double a=Mth.wrapDegrees(m.player.getYRot()-yaw);
        return a < -11 ? 0 : a>11 ? 2 : 1;
    }
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(m.level==null||m.player==null||m.screen!=null||m.player.isSpectator())return;
        int button=e.getButton();
        if(current(m)){
            if(button<=1)e.setCanceled(true);
            if(e.getAction()==GLFW.GLFW_PRESS){
                if(button==1&&ready){valves^=1<<selected(m);trace("valves="+valves);}
                if(button==2){e.setCanceled(true);close(m);}
            }
        }else if(button==1&&e.getAction()==GLFW.GLFW_PRESS&&trumpet(m.player.getMainHandItem())&&
                 m.hitResult!=null&&m.hitResult.getType()==HitResult.Type.MISS){
            e.setCanceled(true);
            if(m.getSoundManager().getSoundEvent(id("trumpetnote.ff.58"))==null){
                m.player.displayClientMessage(Component.literal("小号逐音录音未安装"),true);return;
            }
            level=m.level;stack=m.player.getMainHandItem();valves=0;band=0;lastAim=-1;ready=false;
            pitch=m.player.getXRot();yaw=m.player.getYRot();guide=Screen.hasShiftDown()?null:new TrumpetGuide();trace("open mode="+(guide==null?"free":"guide"));
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(level==null)return;
        var m=Minecraft.getInstance();
        if(!current(m)){close(m);return;}
        if(m.screen!=null||m.isPaused()||!m.isWindowActive()){release(m);ready=false;if(guide!=null)guide.interrupt();return;}
        if(!ready){
            ready=!down(m,0)&&!down(m,1);
            if(!ready)return;
        }
        // Discrete harmonic bands with hysteresis, rather than a chromatic mouse axis.
        float v=pitch-m.player.getXRot();
        while(band+1<TrumpetFingering.bands()&&v>(band+.60f)*8)band++;
        while(band>0&&v<(band-.60f)*8)band--;
        if(TRACE){
            int axis=selected(m), aim=band*3+axis;
            if(aim!=lastAim){
                lastAim=aim;trace("aim band="+band+" axis="+axis);
            }
        }
        boolean breath=down(m,0);
        if(guide!=null){
            int old=guide.index, t=guide.tick;
            if(guide.next(band,valves,breath))trace("guide hit="+(old+1));
            if(t<TrumpetGuide.ARRIVAL&&guide.tick==TrumpetGuide.ARRIVAL)trace("guide ready="+(guide.index+1));
        }
        int n=TrumpetFingering.actual(band,valves);
        if(!down(m,0)||!TrumpetFingering.has(n)){release(m);}
        else if(lastNote!=n){
            release(m);lastNote=n;
            tone=new Tone(m,n);m.getSoundManager().play(tone);
            trace("on midi="+n+" band="+band+" valves="+valves);
        }
        if(guide==null&&m.level.getGameTime()%4==0){
            StringBuilder b=new StringBuilder("小号  ");
            for(int i=0;i<3;i++)b.append(i==selected(m)?"§e":"§7").append(i+1).append((valves&(1<<i))!=0?"● ":"○ ");
            b.append("§r ").append(TrumpetFingering.label(n+2)).append(lastNote<0?"  ·  静音":"  ·  吹奏")
                .append("  §8|§r 左键吹 / 左右选阀 / 右键切换 / 中键退出");
            m.player.displayClientMessage(Component.literal(b.toString()),true);
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        var m=Minecraft.getInstance();
        if(guide==null||!current(m)||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var pos=m.player.getPosition(dt);var cam=e.getCamera().getPosition();
        var p=new PoseStack();p.translate(pos.x-cam.x,pos.y+m.player.getEyeHeight()-cam.y,pos.z-cam.z);
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        var bs=m.renderBuffers().bufferSource();var v=bs.getBuffer(RenderType.debugQuads());
        var c=guide.cue();
        int active=guide.open()?0xffd68c:0x77bcb9;
        ThereminClient.box(p,v,0x4f858c,-.78,-.012,Z,.77,.012,Z+.014);
        ThereminClient.box(p,v,active,-.57,-.120,Z-.02,-.55,.117,Z+.015);
        if(c!=null&&!PianoFish.MESHES.isEmpty()){
            double x=-.55+1.24*(1.-Mth.clamp((guide.tick+dt)/TrumpetGuide.ARRIVAL,0,1));
            p.pushPose();p.translate(x,.058,Z-.031);
            var frames=PianoFish.MESHES.get(guide.index%PianoFish.MESHES.size());
            for(var f:frames.get(Math.floorMod((int)((m.level.getGameTime()+dt)*.62),frames.size())))
                ThereminClient.box(p,v,f.color(),(f.y()-.5)*.27,f.x()*.24,f.z()*.055,
                    (f.Y()-.5)*.27,f.X()*.24,f.Z()*.055);
            p.popPose();
        }
        int goal=c==null?-1:c.valves();
        double cy=-.51;
        for(var patch:TrumpetValveRegions.PATCHES){
            int bits=patch.mask();
            int fill=bits==goal?0xc48d42:0x27505b;
            if(patch.edge())fill=bits==valves?0xa6e6bc:bits==goal?0xffdaa1:0x609599;
            double x=patch.x0()*TrumpetValveRegions.STEP-TrumpetValveRegions.WIDTH/2;
            double y=cy+patch.y()*TrumpetValveRegions.STEP-TrumpetValveRegions.HEIGHT/2;
            ThereminClient.box(p,v,fill,x,y,Z,x+TrumpetValveRegions.STEP*(patch.x1()-patch.x0()),
                y+TrumpetValveRegions.STEP,Z+.006);
        }
        int zero=goal==0?0xffd28a:valves==0?0xffb1edc1:0xffcfe4de;
        bs.endBatch(RenderType.debugQuads());
        for(int i=1;i<8;i++){
            var a=TrumpetValveRegions.LABELS[i];
            label(m,p,bs,TrumpetValveRegions.name(i),a[0],cy+a[1],i==goal?0xfffff5d9:0xffecf4f5,.0058f);
        }
        label(m,p,bs,"圈外 · 全松",0,cy-.47,zero,.0060f);
        if(c==null)label(m,p,bs,"跟奏完成  "+guide.count()+" / "+guide.count(),0,.30,0xffb7e9de,.010f);
        else {
            String cueText="第"+(guide.index+1)+"鱼  ·  "+TrumpetFingering.label(TrumpetFingering.actual(c.band(),c.valves())+2)
                +"  ·  "+(band<c.band()?"抬视角":band>c.band()?"降视角":"音区已对准");
            label(m,p,bs,cueText,0,.29,0xffffd198,.0080f);
            String what=guide.open()?(valves==c.valves()?"吹：按住左键":"先配好亮起的阀")
                :(guide.tick==0&&down(m,0)?"松开左键准备下一个音":"等鱼到金线再吹");
            label(m,p,bs,what,0,.16,0xffe6f2ec,.0065f);
        }
        label(m,p,bs,"金色是目标 · 绿边是当前",0,-1.09,0xffcce6e4,.0061f);
        bs.endBatch();
    }
    private static void label(Minecraft m,PoseStack p,MultiBufferSource.BufferSource b,String text,double x,double y,int color,float scale){
        p.pushPose();p.translate(x,y,Z-.065);p.scale(-scale,-scale,scale);
        m.font.drawInBatch(text,-m.font.width(text)/2f,-3,color,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,15728880);
        p.popPose();
    }
    private static void release(Minecraft m){
        if(tone!=null){m.getSoundManager().stop(tone);tone=null;trace("off");}
        lastNote=-1;
    }
    private static void close(Minecraft m){release(m);level=null;stack=null;ready=false;guide=null;}
    private static void trace(String s){if(TRACE)System.out.println("AQUA_TRUMPET "+s);}
    private static final class Tone extends AbstractTickableSoundInstance {
        private final Minecraft m;
        Tone(Minecraft m,int n){
            super(SoundEvent.createVariableRangeEvent(id("trumpetnote.ff."+n)),SoundSource.PLAYERS,RandomSource.create());
            this.m=m;this.volume=.79f;this.pitch=1;this.looping=false;this.relative=false;tick();
        }
        @Override public void tick(){
            if(m.player==null){stop();return;}
            x=m.player.getX();y=m.player.getY()+1.4;z=m.player.getZ();
        }
    }
    private TrumpetClient(){}
}

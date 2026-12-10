package dev.realwalkers.aquaticorchestra;

import net.minecraft.client.Minecraft;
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
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class TrumpetClient {
    private static int valves,band,lastNote=-1;
    private static boolean ready;
    private static float yaw,pitch;
    private static Object level,stack;
    private static Tone tone;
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
            level=m.level;stack=m.player.getMainHandItem();valves=0;band=0;ready=false;
            pitch=m.player.getXRot();yaw=m.player.getYRot();trace("open");
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(level==null)return;
        var m=Minecraft.getInstance();
        if(!current(m)){close(m);return;}
        if(m.screen!=null||m.isPaused()){release(m);ready=false;return;}
        if(!ready){
            ready=!down(m,0)&&!down(m,1);
            if(!ready)return;
        }
        // Discrete harmonic bands with hysteresis, rather than a chromatic mouse axis.
        float v=pitch-m.player.getXRot();
        while(band+1<TrumpetFingering.bands()&&v>(band+.60f)*8)band++;
        while(band>0&&v<(band-.60f)*8)band--;
        int n=TrumpetFingering.actual(band,valves);
        if(!down(m,0)||!TrumpetFingering.has(n)){release(m);}
        else if(lastNote!=n){
            release(m);lastNote=n;
            tone=new Tone(m,n);m.getSoundManager().play(tone);
            trace("on midi="+n+" band="+band+" valves="+valves);
        }
        if(m.level.getGameTime()%4==0){
            StringBuilder b=new StringBuilder("小号  ");
            for(int i=0;i<3;i++)b.append(i==selected(m)?"§e":"§7").append(i+1).append((valves&(1<<i))!=0?"● ":"○ ");
            b.append("§r ").append(TrumpetFingering.label(n+2)).append(lastNote<0?"  ·  静音":"  ·  吹奏")
                .append("  §8|§r 左键吹 / 左右选阀 / 右键切换 / 中键退出");
            m.player.displayClientMessage(Component.literal(b.toString()),true);
        }
    }
    private static void release(Minecraft m){
        if(tone!=null){m.getSoundManager().stop(tone);tone=null;trace("off");}
        lastNote=-1;
    }
    private static void close(Minecraft m){release(m);level=null;stack=null;ready=false;}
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

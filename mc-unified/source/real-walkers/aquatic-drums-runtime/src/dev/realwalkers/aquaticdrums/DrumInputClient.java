package dev.realwalkers.aquaticdrums;

import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=AquaticDrums.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.GAME)
public final class DrumInputClient {
    private static final boolean[] held=new boolean[2];
    private static final KeyMapping[] KEYS=AquaticDrums.PAD_KEYS.stream().map(key->
        new KeyMapping("key.aquaticdrums."+key, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN,
                       "key.categories.aquaticdrums")).toArray(KeyMapping[]::new);
    private static final int[] keyboard={-1,-1};
    private static int tick;
    static void registerKeys(RegisterKeyMappingsEvent e){for(var k:KEYS)e.register(k);}
    private static boolean ready(Minecraft m){
        return m.player!=null&&m.screen==null&&DrumInput.clientKit&&m.player.getMainHandItem().is(AquaticDrums.STICK.get());
    }
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        int hand=e.getButton();
        if(hand<0||hand>1||m.player==null||m.screen!=null||!m.player.getMainHandItem().is(AquaticDrums.STICK.get()))return;
        boolean air=m.hitResult!=null&&m.hitResult.getType()==net.minecraft.world.phys.HitResult.Type.MISS;
        if(!DrumInput.clientKit){
            if(e.getAction()==GLFW.GLFW_PRESS){
                PacketDistributor.sendToServer(new DrumInput.Hand(hand,air?4:6,-1));
                if(air)e.setCanceled(true);
            }
            return;
        }
        e.setCanceled(true);
        if(keyboard[hand]>=0)return;
        if(e.getAction()==GLFW.GLFW_RELEASE){
            held[hand]=false;
            PacketDistributor.sendToServer(new DrumInput.Hand(hand,0,-1));
        }else if(e.getAction()==GLFW.GLFW_PRESS){
            held[hand]=true;
            int target=m.hitResult instanceof EntityHitResult h?h.getEntity().getId():-1;
            int action=m.hitResult!=null&&m.hitResult.getType()==net.minecraft.world.phys.HitResult.Type.MISS?4:1;
            PacketDistributor.sendToServer(new DrumInput.Hand(hand,action,target));
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        var m=Minecraft.getInstance();
        if(m.player==null||m.getConnection()==null){DrumInput.clientKit=false;held[0]=held[1]=false;keyboard[0]=keyboard[1]=-1;return;}
        for(int h=0;h<2;h++){
            if(keyboard[h]>=0){
                if(!ready(m)||!KEYS[keyboard[h]].isDown()){
                    keyboard[h]=-1;PacketDistributor.sendToServer(new DrumInput.Hand(h,0,-1));
                }else if(tick%3==0)PacketDistributor.sendToServer(new DrumInput.Hand(h,2,-1));
            }
            if(!held[h])continue;
            if(!ready(m)||GLFW.glfwGetMouseButton(m.getWindow().getWindow(),h)!=GLFW.GLFW_PRESS){
                held[h]=false;
                PacketDistributor.sendToServer(new DrumInput.Hand(h,0,-1));
            }else if(tick%3==0)PacketDistributor.sendToServer(new DrumInput.Hand(h,2,-1));
        }
        for(int i=0;i<KEYS.length;i++)while(KEYS[i].consumeClick())if(ready(m)){
            if(i==0){PacketDistributor.sendToServer(new DrumInput.Hand(2,3,0));continue;}
            int free=!held[0]&&keyboard[0]<0?0:!held[1]&&keyboard[1]<0?1:-1;
            if(free>=0){
                keyboard[free]=i;PacketDistributor.sendToServer(new DrumInput.Hand(free,3,i));
            }
        }
        tick++;
    }
}

package dev.realwalkers.aquaticdrums;

import com.mojang.logging.LogUtils;
import java.io.File;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid=AquaticDrums.ID)
public final class DrumViewQA {
  private static int ticks, taken;
  private static volatile int photo;
  private static final org.slf4j.Logger LOG=LogUtils.getLogger();
  private static boolean enabled(){return Boolean.getBoolean("aquaticdrums.viewQA");}
  private static void view(ServerPlayer p,float yaw,float pitch){
    p.teleportTo(p.serverLevel(),192.5,245,193.10,Set.of(),yaw,pitch);
    LOG.info("DRUM_VIEW QA framing yaw={} pitch={} (normal eye-level, no look-up)",yaw,pitch);
  }
  @SubscribeEvent public static void server(PlayerTickEvent.Post e){
    if(!enabled()||!(e.getEntity() instanceof ServerPlayer p)||!p.server.isSingleplayer()||
       !p.server.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString().equals("AquaticDrumQA"))return;
    int t=++ticks;
    if(t==45){
      var level=p.server.overworld();
      for(int x=185;x<=201;x++)for(int z=185;z<=201;z++)
        level.setBlockAndUpdate(new BlockPos(x,244,z),Blocks.SMOOTH_QUARTZ.defaultBlockState());
      level.setDayTime(5500);p.setGameMode(GameType.CREATIVE);
      p.teleportTo(level,192.5,245,193.5,Set.of(),0,31);
      p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,AquaticDrums.STICK.get().getDefaultInstance());
    }
    if(t==66){DrumKitController.relocate(p);view(p,0,37);}
    if(t==88)photo=1;
    if(t==105)view(p,-37,36);
    if(t==123)photo=2;
    if(t==152)view(p,37,30);
    if(t==182)photo=3;
    if(t==190)view(p,14,33);
    if(t==216)photo=4;
    if(t==230)LOG.info("DRUM_TEST COMPLETE vista observations={}",taken);
  }
  @SubscribeEvent public static void frame(ClientTickEvent.Post e){
    if(!enabled())return;
    var mc=Minecraft.getInstance();
    if(mc.player==null||mc.level==null)return;
    mc.options.setCameraType(CameraType.FIRST_PERSON);
    mc.options.hideGui=true;
    if(mc.options.fov().get()!=55)mc.options.fov().set(55);
    if(photo<=taken)return;
    int i=photo;taken=i;
    var f=new File(System.getProperty("aquaticdrums.qaOut","/tmp"));
    Screenshot.grab(f,"drum-view-"+i+".png",mc.getMainRenderTarget(),msg->LOG.info("DRUM_VIEW QA screenshot={} fov={} {}",i,mc.options.fov().get(),msg.getString()));
  }
}

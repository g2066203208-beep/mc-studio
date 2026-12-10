package dev.realwalkers.aquaticdrums;
import java.io.File;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
@EventBusSubscriber(modid=AquaticDrums.ID)
public final class DrumLiveQA {
 static int i;
 static volatile boolean shot,view;
 static final varLog LOG=new varLog();
 static class varLog {void info(String s,Object...a){com.mojang.logging.LogUtils.getLogger().info(s,a);}}
 @SubscribeEvent public static void server(PlayerTickEvent.Post e){
  if(!Boolean.getBoolean("aquaticdrums.liveQA")||!(e.getEntity() instanceof ServerPlayer p)
     ||!p.server.isSingleplayer()||!p.server.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString().equals("AquaticDrumQA"))return;
  int t=++i;
  if(t==45){
   var w=p.server.overworld();
   for(int x=185;x<=200;x++)for(int z=185;z<=200;z++)
    w.setBlockAndUpdate(new BlockPos(x,244,z),Blocks.SMOOTH_QUARTZ.defaultBlockState());
   w.setDayTime(5000);p.setGameMode(GameType.CREATIVE);
   p.teleportTo(w,192.5,245,193.5,Set.of(),0,14);
   p.getInventory().setItem(p.getInventory().selected,AquaticDrums.STICK.get().getDefaultInstance());view=true;
   var ids=BuiltInRegistries.ITEM.keySet().stream().filter(k->k.getNamespace().equals("aquaticorchestra")).toList();
   LOG.info("DRUM_TEST orchestra_entries={} ids={}",ids.size(),ids);
  }
  if(t==51||t==55||t==59||t==63){
   p.lookAt(EntityAnchorArgument.Anchor.EYES,p.getEyePosition().add(0,10,0));
   DrumSummonRhythm.handle(p,new DrumInput.Hand(1,4,-1));
   if(t==59 && !DrumKitController.canCountInHere(p))throw new IllegalStateException("stage spawned before fourth tap");
   if(t==63 && DrumKitController.canCountInHere(p))throw new IllegalStateException("stage not spawned on fourth tap");
  }
  if(t==65){
   var sn=p.serverLevel().getEntitiesOfClass(Interaction.class,p.getBoundingBox().inflate(8),v->v.getTags().contains("aquaticdrums.hit.snare")).stream().findFirst().orElseThrow();
   p.lookAt(EntityAnchorArgument.Anchor.EYES,sn.getBoundingBox().getCenter());
   DrumKitController.input(p,new DrumInput.Hand(0,1,sn.getId()));
   DrumKitController.input(p,new DrumInput.Hand(0,1,sn.getId())); // duplicate must not hit
   DrumKitController.input(p,new DrumInput.Hand(1,3,5)); // direct custom-binding hi-hat
   DrumKitController.input(p,new DrumInput.Hand(2,3,0)); // key bound to bottom pedal
   LOG.info("DRUM_TEST attempted duplicate, two hands and pedal at {}",p.level().getGameTime());
  }
  if(t==68){p.setYRot(p.getYRot()+180);p.setXRot(-14);LOG.info("DRUM_TEST turned away");}
  if(t>=68&&t<=84&&t%3==2){DrumKitController.input(p,new DrumInput.Hand(0,2,-1));DrumKitController.input(p,new DrumInput.Hand(1,2,-1));}
  if(t==85){DrumKitController.input(p,new DrumInput.Hand(0,0,-1));DrumKitController.input(p,new DrumInput.Hand(1,0,-1));LOG.info("DRUM_TEST both released");}
  if(t==90||t==178||t==182||t==186||t==190){
    p.lookAt(EntityAnchorArgument.Anchor.EYES,p.getEyePosition().add(0,10,0));
    DrumSummonRhythm.handle(p,new DrumInput.Hand(0,4,-1)); }
  if(t==106){p.teleportTo(p.serverLevel(),192.5,245,191.5,Set.of(),0,0);}
  if(t==132){shot=true;}
  if(t==290)p.teleportTo(p.serverLevel(),198.5,245,193.5,Set.of(),0,-70);
  if(t==296||t==300||t==304||t==308){
    p.lookAt(EntityAnchorArgument.Anchor.EYES,p.getEyePosition().add(0,10,0));
    DrumSummonRhythm.handle(p,new DrumInput.Hand(0,4,-1));
    if(t==308&&DrumKitController.canCountInHere(p))throw new IllegalStateException("fresh stage not placed after leaving");
  }
  if(t==326){p.teleportTo(p.serverLevel(),198.5,245,191.0,Set.of(),0,0);shot=true;}
  if(t==370){LOG.info("DRUM_TEST COMPLETE");}
 }
 @SubscribeEvent public static void client(ClientTickEvent.Post e){
  var mc=Minecraft.getInstance();
  if(!Boolean.getBoolean("aquaticdrums.liveQA")||mc.player==null||mc.level==null)return;
  if(view){view=false;mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);}
  if(!shot)return;
  shot=false;
  Screenshot.grab(new File(System.getProperty("aquaticdrums.qaOut","/tmp")), "aquatic-drums-live.png",mc.getMainRenderTarget(),msg->LOG.info("DRUM_TEST screenshot {}",msg.getString()));
 }
}

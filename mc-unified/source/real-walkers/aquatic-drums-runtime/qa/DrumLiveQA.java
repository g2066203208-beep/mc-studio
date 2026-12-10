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
 static final java.util.Set<String> received=java.util.concurrent.ConcurrentHashMap.newKeySet();
 static final java.util.Set<String> expected=Set.of("kick","snare","high_tom","mid_tom","floor_tom","hi_hat","crash","ride","rim_wood","stick_clack");
 static volatile boolean shot,view;
 static net.minecraft.nbt.CompoundTag crashBase,kickBase,pedalBase;
 static float crashTiltA,kickDepth;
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
  if(t==113)p.teleportTo(p.serverLevel(),192.5,245,193.5,Set.of(),0,10);
  if(t>=120&&t<=162&&(t-120)%6==0){
    int pad=(t-120)/6;
    if(pad==0){DrumKitController.input(p,new DrumInput.Hand(2,3,0));}
    else {DrumKitController.input(p,new DrumInput.Hand(0,3,pad));DrumKitController.input(p,new DrumInput.Hand(0,0,-1));}
  }
  if(t==166){
   var sn=p.serverLevel().getEntitiesOfClass(Interaction.class,p.getBoundingBox().inflate(8),v->v.getTags().contains("aquaticdrums.hit.snare")).stream().findFirst().orElseThrow();
   var b=sn.getBoundingBox();
   p.lookAt(EntityAnchorArgument.Anchor.EYES,new net.minecraft.world.phys.Vec3(b.minX+.015,b.maxY-.004,(b.minZ+b.maxZ)*.5));
   DrumKitController.input(p,new DrumInput.Hand(0,1,sn.getId()));
   DrumKitController.input(p,new DrumInput.Hand(0,0,-1));
  }
  if(t==90||t==178||t==182||t==186||t==190){
    p.lookAt(EntityAnchorArgument.Anchor.EYES,p.getEyePosition().add(0,10,0));
    DrumSummonRhythm.handle(p,new DrumInput.Hand(0,4,-1)); }
  if(t==106){p.teleportTo(p.serverLevel(),192.5,245,191.5,Set.of(),0,0);}
  if(t==132){shot=true;}
  if(Boolean.getBoolean("aquaticdrums.impactQA")){
   if(t==198)p.teleportTo(p.serverLevel(),192.5,245,193.5,Set.of(),0,19);
   if(t==200){
    crashBase=displayState(p,"rebuilt_crash");hitEdge(p,"crash",false);
   }
   if(t==201){
    var state=displayState(p,"rebuilt_crash");
    crashTiltA=state.getList("left_rotation",5).getFloat(2);
    if(Math.abs(crashTiltA)<.005)throw new IllegalStateException("crash did not respond to edge hit");
    LOG.info("DRUM_IMPACT_LIVE first_edge z_rotation={}",crashTiltA);
   }
   if(t==220)hitEdge(p,"crash",true);
   if(t==221){
    float next=displayState(p,"rebuilt_crash").getList("left_rotation",5).getFloat(2);
    LOG.info("DRUM_IMPACT_LIVE opposite_edge z_rotation={}",next);
    if(crashTiltA*next>=0 || Math.abs(next)<.005)throw new IllegalStateException("opposite crash impact did not invert tilt");
   }
   if(t==235&&!same(crashBase,displayState(p,"rebuilt_crash")))throw new IllegalStateException("crash drift");
   if(t==238){
    var k=displayState(p,"rebuilt_kick");kickBase=k;kickDepth=k.getList("scale",5).getFloat(2);
    pedalBase=displayState(p,"rebuilt_kick_pedal");
    DrumKitController.input(p,new DrumInput.Hand(2,3,0));
   }
   if(t==239){
    var k=displayState(p,"rebuilt_kick");float changed=k.getList("scale",5).getFloat(2);
    var ped=displayState(p,"rebuilt_kick_pedal");
    if(changed>=kickDepth||same(pedalBase,ped))throw new IllegalStateException("kick axis or pedal did not move");
    LOG.info("DRUM_IMPACT_LIVE kick depth {} -> {} and pedal moved",kickDepth,changed);
   }
   if(t==253){
    if(!same(kickBase,displayState(p,"rebuilt_kick"))||!same(pedalBase,displayState(p,"rebuilt_kick_pedal")))
      throw new IllegalStateException("kick or pedal drift");
    LOG.info("DRUM_IMPACT_LIVE PASS");
   }
  }
  if(t==290)p.teleportTo(p.serverLevel(),198.5,245,193.5,Set.of(),0,-70);
  if(t==296||t==300||t==304||t==308){
    p.lookAt(EntityAnchorArgument.Anchor.EYES,p.getEyePosition().add(0,10,0));
    DrumSummonRhythm.handle(p,new DrumInput.Hand(0,4,-1));
    if(t==308&&DrumKitController.canCountInHere(p))throw new IllegalStateException("fresh stage not placed after leaving");
  }
  if(t==326){p.teleportTo(p.serverLevel(),198.5,245,191.0,Set.of(),0,0);shot=true;}
  if(t==370){LOG.info("DRUM_TEST COMPLETE");}
 }
 static boolean same(net.minecraft.nbt.CompoundTag a,net.minecraft.nbt.CompoundTag b){
  for(String n:java.util.List.of("left_rotation","right_rotation","scale","translation")){
   var x=a.getList(n,5);var y=b.getList(n,5);
   if(x.size()!=y.size())return false;
   for(int j=0;j<x.size();j++)if(Math.abs(x.getFloat(j)-y.getFloat(j))>1e-5)return false;
  }
  return true;
 }
 static net.minecraft.nbt.CompoundTag displayState(ServerPlayer p,String model){
  var e=p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Display.ItemDisplay.class,p.getBoundingBox().inflate(8),
      d-> d.getTags().contains("aquaticdrums.stage")&&BuiltInRegistries.ITEM.getKey(d.getSlot(0).get().getItem()).getPath().equals(model))
      .stream().findFirst().orElseThrow();
  return e.saveWithoutId(new net.minecraft.nbt.CompoundTag()).getCompound("transformation");
 }
 static void hitEdge(ServerPlayer p,String pad,boolean right){
   var h=p.serverLevel().getEntitiesOfClass(Interaction.class,p.getBoundingBox().inflate(8),v->v.getTags().contains("aquaticdrums.hit."+pad)).stream().findFirst().orElseThrow();
   var b=h.getBoundingBox();
   var q=new net.minecraft.world.phys.Vec3((b.minX+b.maxX)*.5 + (right?1:-1)*b.getXsize()*.32,b.maxY-.004,(b.minZ+b.maxZ)*.5);
   p.lookAt(EntityAnchorArgument.Anchor.EYES,q);
   LOG.info("DRUM_IMPACT_LIVE target edge={} at={} eye={} look={}",right,q,p.getEyePosition(),p.getLookAngle());
   DrumKitController.input(p,new DrumInput.Hand(0,1,h.getId()));
   DrumKitController.input(p,new DrumInput.Hand(0,0,-1));
 }
 @SubscribeEvent public static void sound(net.neoforged.neoforge.client.event.sound.PlaySoundEvent e){
  if(!Boolean.getBoolean("aquaticdrums.audioQA")||e.getSound()==null)return;
  var sound=e.getSound();
  var id=sound.getLocation();
  if(!id.getNamespace().equals(AquaticDrums.ID)||!expected.contains(id.getPath()))return;
  var m=Minecraft.getInstance();
  var resolved=sound.resolve(m.getSoundManager());
  var wave=sound.getSound();
  if(resolved==null||wave==null||wave==net.minecraft.client.sounds.SoundManager.EMPTY_SOUND||
      m.getResourceManager().getResource(wave.getPath()).isEmpty()){
     LOG.info("DRUM_AUDIO_TEST missing {}",id);return;
  }
  if(received.add(id.getPath()))LOG.info("DRUM_AUDIO_TEST heard_event={} resolved={}",id,wave.getPath());
  if(received.containsAll(expected))LOG.info("DRUM_AUDIO_TEST ALL_10_OK");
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

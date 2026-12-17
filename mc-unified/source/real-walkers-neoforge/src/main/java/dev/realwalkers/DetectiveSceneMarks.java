package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.Direction;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

/** Pixel effects and playable maintenance. The case ledger never depends on these marks. */
@EventBusSubscriber(modid="realwalkers")
final class DetectiveSceneMarks {
 private static final int MAX=1536,CASE_MAX=36,PER_VIEW=36;
 private static final long TTL=24000L*3;
 private static final DustParticleOptions RED=new DustParticleOptions(new Vector3f(.43f,.065f,.055f),.74f);
 private static final DustParticleOptions FADED=new DustParticleOptions(new Vector3f(.31f,.13f,.097f),.49f);
 private record Mark(BlockPos floor,UUID incident,long at,byte axis,boolean origin,boolean brushed){}
 // This cache is deliberately not persisted: restarting cannot draw a line from an old body position.
 private record Observed(BlockPos point,long at){}
 private static final class Data extends SavedData {
  static final Factory<Data> FACTORY=new Factory<>(Data::new,Data::load,null);
  final Map<BlockPos,Mark> marks=new LinkedHashMap<>();
  final Map<UUID,Observed> last=new HashMap<>();
  static Data load(CompoundTag n,HolderLookup.Provider ignored){
   var d=new Data();
   for(var value:n.getList("Marks",Tag.TAG_COMPOUND)){
    var t=(CompoundTag)value;if(d.marks.size()>=MAX||!t.hasUUID("Case"))continue;
    var p=BlockPos.of(t.getLong("Floor"));
    d.marks.put(p,new Mark(p,t.getUUID("Case"),t.getLong("At"),(byte)(t.getByte("Axis")&1),t.getBoolean("Origin"),t.getBoolean("Brushed")));
   }return d;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
   var list=new ListTag();for(var m:marks.values()){
    var t=new CompoundTag();t.putLong("Floor",m.floor.asLong());t.putUUID("Case",m.incident);t.putLong("At",m.at);
    t.putByte("Axis",m.axis);t.putBoolean("Origin",m.origin);t.putBoolean("Brushed",m.brushed);list.add(t);
   }n.put("Marks",list);return n;
  }
 }
 private static Data data(ServerLevel l){return l.getDataStorage().computeIfAbsent(Data.FACTORY,"godone_detective_scene_marks");}
 private static BlockPos floor(ServerLevel l,BlockPos point){
  for(int off=0;off>=-2;off--){
   var p=point.offset(0,off,0);
   if(!l.isInWorldBounds(p)||!l.hasChunkAt(p))return null;
   var s=l.getBlockState(p);if(!s.getFluidState().isEmpty())return null;
   if(s.isFaceSturdy(l,p,Direction.UP)&&l.isEmptyBlock(p.above()))return p.immutable();
  }return null;
 }
 private static void add(ServerLevel l,Data d,UUID id,BlockPos p,byte axis,boolean origin){
  if(p==null||d.marks.containsKey(p)||d.marks.size()>=MAX)return;
  if(d.marks.values().stream().filter(m->m.incident.equals(id)).limit(CASE_MAX).count()>=CASE_MAX)return;
  d.marks.put(p,new Mark(p,id,l.getGameTime(),axis,origin,false));d.setDirty();
 }
 static void begin(ServerLevel l,UUID id,BlockPos at){add(l,data(l),id,floor(l,at),(byte)0,true);}
 static void follow(ServerLevel l,UUID id,BlockPos at){
  var d=data(l);long now=l.getGameTime();var previous=d.last.put(id,new Observed(at.immutable(),now));
  if(previous==null||now-previous.at>30)return;
  var from=previous.point;
  int x=at.getX()-from.getX(),z=at.getZ()-from.getZ(),y=at.getY()-from.getY();
  long horizontal=(long)x*x+(long)z*z;
  // Never join teleports, altitude breaks or unloaded intervals with an invented trail.
  if(horizontal==0||horizontal>9||Math.abs(y)>1)return;
  add(l,d,id,floor(l,at),(byte)(Math.abs(x)>=Math.abs(z)?0:1),false);
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  int tick=e.getServer().getTickCount();if(tick%12!=0)return;
  var l=e.getServer().overworld();if(l.players().isEmpty())return;
  var d=data(l);long now=l.getGameTime();
  if(tick%120==0){
   d.last.values().removeIf(v->now-v.at>120);
   if(d.marks.values().removeIf(m->now-m.at>=TTL))d.setDirty();
  }
  for(var p:l.players()){
   int budget=PER_VIEW;
   for(var m:d.marks.values()){
    if(!m.floor.closerToCenterThan(p.position(),22)||!l.hasChunkAt(m.floor)||!l.isEmptyBlock(m.floor.above())||
      !l.getBlockState(m.floor).isFaceSturdy(l,m.floor,Direction.UP))continue;
    var dust=m.brushed||now-m.at>=TTL/2?FADED:RED;
    for(int i=-1;i<=1;i++){
     double a=i*.19, b=m.origin&&i!=0?.15:0;
     l.sendParticles(p,dust,false,m.floor.getX()+.5+(m.axis==0?a:b),m.floor.getY()+1.024,
       m.floor.getZ()+.5+(m.axis==0?b:a),1,0,0,0,0);
    }
    if(--budget==0)break;
   }
  }
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void brush(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!e.getItemStack().is(Items.BRUSH)||
    !(e.getEntity() instanceof ServerPlayer p)||!p.isAlive()||p.isSpectator()||!(e.getLevel() instanceof ServerLevel l)||l!=l.getServer().overworld())return;
  var pos=e.getPos();var d=data(l);var m=d.marks.get(pos);if(m==null||e.getFace()!=Direction.UP)return;
  var hit=p.pick(4.5,1,false);
  if(!(hit instanceof BlockHitResult block)||block.getType()!=net.minecraft.world.phys.HitResult.Type.BLOCK||!block.getBlockPos().equals(pos))return;
  e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
  if(p.getCooldowns().isOnCooldown(Items.BRUSH))return;
  if(DetectiveCases.sceneOpen(l,m.incident)){
   p.displayClientMessage(net.minecraft.network.chat.Component.literal("案件尚未归档，现场暂不开放清理。"),true);return;
  }
  p.getCooldowns().addCooldown(Items.BRUSH,12);
  p.swing(e.getHand(),true);
  l.playSound(null,pos,SoundEvents.BRUSH_GENERIC,SoundSource.BLOCKS,.65f,1f);
  l.sendParticles(ParticleTypes.POOF,pos.getX()+.5,pos.getY()+1.08,pos.getZ()+.5,4,.15,.06,.15,.015);
  if(m.brushed)d.marks.remove(pos);
  else d.marks.put(pos,new Mark(pos,m.incident,m.at,m.axis,m.origin,true));
  d.setDirty();
 }
}

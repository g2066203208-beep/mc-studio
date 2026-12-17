package dev.realwalkers;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Temporary native terrain substitution. No noPhysics flag, broad collision bypass or permanent carving. */
@EventBusSubscriber(modid="realwalkers")
final class AbyssMudTransit {
 static final int SOURCE_TICKS=62,FIRST_ROOF_TICKS=116;
 private static final boolean QA=Boolean.getBoolean("godone.qa.abyssContest");
 private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
 private static final TicketType<ChunkPos> RESTORE=TicketType.create("godone_abyss_mud_restore",Comparator.comparingLong(ChunkPos::toLong));
 private static final Map<MinecraftServer,Map<UUID,Run>> RUNS=new WeakHashMap<>();
 private static final Map<MinecraftServer,Map<BlockPos,Long>> TRAIL=new WeakHashMap<>();
 private record Run(long start,Vec3 safe){}
 private static final class Journal extends SavedData{
  static final Factory<Journal> F=new Factory<>(Journal::new,Journal::load,null);
  final Map<BlockPos,BlockState> original=new HashMap<>();
  final Set<ChunkPos> held=new HashSet<>();
  static Journal load(CompoundTag n,HolderLookup.Provider p){
   var j=new Journal();var blocks=p.lookupOrThrow(Registries.BLOCK);
   for(var v:n.getList("Changes",Tag.TAG_COMPOUND)){
    if(j.original.size()>=128)break;
    var t=(CompoundTag)v;j.original.put(BlockPos.of(t.getLong("Pos")),NbtUtils.readBlockState(blocks,t.getCompound("State")));
   }return j;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider p){
   var list=new ListTag();original.forEach((pos,st)->{var t=new CompoundTag();t.putLong("Pos",pos.asLong());t.put("State",NbtUtils.writeBlockState(st));list.add(t);});
   n.put("Changes",list);return n;
  }
 }
 private static Journal journal(ServerLevel l){return l.getDataStorage().computeIfAbsent(Journal.F,"godone_abyss_terrain_restore");}
 static boolean active(LivingEntity p){return p.level() instanceof ServerLevel l&&RUNS.getOrDefault(l.getServer(),Map.of()).containsKey(p.getUUID());}
 static void begin(LivingEntity p){
  if(!(p.level() instanceof ServerLevel l)||l!=l.getServer().overworld()||!p.isAlive())return;
  var runs=RUNS.computeIfAbsent(l.getServer(),k->new HashMap<>());
  if(runs.size()>=4||runs.containsKey(p.getUUID()))return;
  runs.put(p.getUUID(),new Run(l.getGameTime(),p.position()));
  if(p instanceof ServerPlayer player)AbyssVeilPacket.send(player,AbyssVeilPacket.OPEN);
 }
 private static boolean terrain(BlockState st){
  return st.getFluidState().isEmpty()&&!st.hasBlockEntity()&&
      (st.is(BlockTags.BASE_STONE_OVERWORLD)||st.is(BlockTags.DIRT)||st.is(Blocks.SAND)||st.is(Blocks.RED_SAND)||st.is(Blocks.GRAVEL)||st.is(Blocks.CLAY)||st.is(Blocks.SNOW_BLOCK)||st.is(BlockTags.PLANKS)||st.is(Blocks.COBBLESTONE)||st.is(Blocks.STONE_BRICKS)||st.is(Blocks.BRICKS)||st.is(Blocks.DEEPSLATE_BRICKS));
 }
 private static Set<BlockPos> contact(ServerLevel l,LivingEntity p,Journal j){
  var box=p.getBoundingBox().inflate(.07,0,.07).expandTowards(0,-.6,0);
  var cells=new HashSet<BlockPos>();
  for(var pos:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))){
   if(!l.hasChunkAt(pos)||l.isOutsideBuildHeight(pos)||GodoneAbyss.protectedGround(l,pos)||l.getBlockEntity(pos)!=null)continue;
   var st=l.getBlockState(pos);if(st.is(GodoneAbyss.mudBlock())||terrain(st))cells.add(pos.immutable());
  }
  return cells;
 }
 static void traceShade(ServerLevel l,net.minecraft.world.entity.Entity shade,Vec3 next){
  if(l!=l.getServer().overworld()||GodoneAbyss.mudBlock()==null)return;
  var box=shade.getBoundingBox().move(next.subtract(shade.position())).inflate(.095);
  var j=journal(l);var trail=TRAIL.computeIfAbsent(l.getServer(),k->new HashMap<>());
  int cap=36;
  for(var cell:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))){
   if(cap--<=0||j.original.size()>=128)break;
   if(!l.hasChunkAt(cell)||l.isOutsideBuildHeight(cell)||GodoneAbyss.protectedGround(l,cell))continue;
   var old=l.getBlockState(cell);
   if(old.is(GodoneAbyss.mudBlock())&&j.original.containsKey(cell)){trail.put(cell.immutable(),l.getGameTime()+3);continue;}
   if(terrain(old)&&l.getBlockEntity(cell)==null){
    var pos=cell.immutable();hold(l,j,pos);j.original.put(pos,old);j.setDirty();
    if(l.setBlock(pos,GodoneAbyss.mudBlock().defaultBlockState(),FLAGS))trail.put(pos,l.getGameTime()+3);
    else {j.original.remove(pos);j.setDirty();}
   }
  }
 }
 private static void hold(ServerLevel l,Journal j,BlockPos pos){
  var c=new ChunkPos(pos);if(j.held.add(c))l.getChunkSource().addRegionTicket(RESTORE,c,1,c);
 }
 private static void release(ServerLevel l,Journal j,Set<BlockPos> occupied){
  j.original.keySet().forEach(p->hold(l,j,p));
  var it=j.original.entrySet().iterator();
  while(it.hasNext()){
   var e=it.next();var p=e.getKey();if(occupied.contains(p)||!l.hasChunkAt(p))continue;
   if(l.getBlockState(p).is(GodoneAbyss.mudBlock())){
    l.setBlock(p,e.getValue(),FLAGS);
    if(QA)System.out.println("GODONE_ABYSS_MUD_RESTORE cell="+p+" exact="+(l.getBlockState(p)==e.getValue())+" state="+e.getValue());
   }
   it.remove();j.setDirty();
  }
  var active=new HashSet<ChunkPos>();
  j.original.keySet().forEach(p->active.add(new ChunkPos(p)));
  for(var hold=j.held.iterator();hold.hasNext();){
   var c=hold.next();
   if(!active.contains(c)){l.getChunkSource().removeRegionTicket(RESTORE,c,1,c);hold.remove();}
  }
 }
 private static void reset(LivingEntity p,Run r){
  if(p.level() instanceof ServerLevel l&&l==l.getServer().overworld()&&p.isAlive()){
   // Do not leave a player buried when a transfer is interrupted.
   if(p.getY()<r.safe.y-.1)p.teleportTo(r.safe.x,r.safe.y,r.safe.z);
   p.setDeltaMovement(Vec3.ZERO);p.hurtMarked=true;p.fallDistance=0;
  }
  if(p instanceof ServerPlayer player)AbyssVeilPacket.send(player,AbyssVeilPacket.CANCEL);
 }
 @SubscribeEvent public static void advance(ServerTickEvent.Post e){
  var s=e.getServer();var l=s.overworld();if(GodoneAbyss.mudBlock()==null)return;
  var runs=RUNS.get(s);
  var trail=TRAIL.get(s);
  if((runs==null||runs.isEmpty())&&(trail==null||trail.isEmpty())&&l.getGameTime()%20!=0)return;
  var j=journal(l);var occupied=new HashSet<BlockPos>();
  if(trail!=null){trail.entrySet().removeIf(a->a.getValue()<l.getGameTime());occupied.addAll(trail.keySet());}
  if(runs!=null)for(var it=runs.entrySet().iterator();it.hasNext();){
   var entry=it.next();var run=entry.getValue();
   var entity=l.getEntity(entry.getKey());
   if(!(entity instanceof LivingEntity p)||!p.isAlive()){it.remove();continue;}
   if(GodoneAbyss.protectedGround(l,p.blockPosition())||p.isSpectator()
      ||l.getGameTime()-run.start>=SOURCE_TICKS){
    if(GodoneAbyss.protectedGround(l,p.blockPosition())||p.isSpectator()||!GodoneAbyss.finishCapture(p))reset(p,run);
    it.remove();continue;
   }
   var cells=contact(l,p,j);occupied.addAll(cells);
   for(var pos:cells){
    var old=l.getBlockState(pos);
    if(terrain(old)&&j.original.size()<128&&!j.original.containsKey(pos)){
     hold(l,j,pos);j.original.put(pos,old);j.setDirty();
     if(!l.setBlock(pos,GodoneAbyss.mudBlock().defaultBlockState(),FLAGS)){j.original.remove(pos);j.setDirty();}
     else if(QA)System.out.println("GODONE_ABYSS_MUD_CONVERT cell="+pos+" state="+old+" target="+p.getUUID());
    }
   }
   if(l.getGameTime()-run.start<46){
    p.setDeltaMovement(0,-.19,0);p.hurtMarked=true;p.fallDistance=0;
   }
  }
  release(l,j,occupied);
 }
 @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){
  if(!(event.getEntity() instanceof ServerPlayer p)||p.getServer()==null)return;
  var runs=RUNS.get(p.getServer());var old=runs==null?null:runs.remove(p.getUUID());
  if(old!=null)reset(p,old);
 }
 @SubscribeEvent public static void stopping(ServerStoppingEvent event){
  var s=event.getServer();var l=s.overworld();var runs=RUNS.remove(s);TRAIL.remove(s);
  if(runs!=null)runs.forEach((id,run)->{if(l.getEntity(id) instanceof LivingEntity p)reset(p,run);});
  if(GodoneAbyss.mudBlock()!=null){
   var j=journal(l);for(var pos:j.original.keySet())l.getChunkAt(pos);
   release(l,j,Set.of());
  }
 }
}

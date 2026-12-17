package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import dev.realwalkers.HouseInspectionRules.Use;

@EventBusSubscriber(modid="realwalkers")
public final class HouseInspection{
 private static final ResourceLocation LEDGER=ResourceLocation.fromNamespaceAndPath("realwalkers","inspection_ledger");
 private static final Direction[] CARD={Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST};
 private static final int LIMIT_AREA=128,MAX_CONTRACTS=1024,MAX_WORK_BLOCKS=2400;
 private record Job(String town,UUID patron,UUID worker,int pay,Use use,boolean municipal,boolean complete,Set<Long> placed){
  Job accept(UUID u){return new Job(town,patron,u,pay,use,municipal,false,new HashSet<>());}
  Job drop(){return new Job(town,patron,null,pay,use,municipal,false,Set.of());}
  Job close(){return new Job(town,patron,worker,pay,use,municipal,true,Set.of());}
 }
 private static final class Data extends SavedData{
  static final Factory<Data> FACTORY=new Factory<>(Data::new,Data::load,null);
  final Map<Long,Job> jobs=new HashMap<>();
  static Data load(CompoundTag n,HolderLookup.Provider p){
   var d=new Data();for(var entry:n.getList("Work",Tag.TAG_COMPOUND)){
    var t=(CompoundTag)entry;if(d.jobs.size()>=MAX_CONTRACTS||t.getString("Town").isBlank()||(!t.getBoolean("Public")&&!t.hasUUID("Patron")))continue;
    try{var marks=new HashSet<Long>();Arrays.stream(t.getLongArray("Placed")).limit(MAX_WORK_BLOCKS).forEach(marks::add);
     d.jobs.put(t.getLong("Chunk"),new Job(t.getString("Town"),t.hasUUID("Patron")?t.getUUID("Patron"):null,t.hasUUID("Worker")?t.getUUID("Worker"):null,
      Math.clamp(t.getInt("Pay"),1,64),Use.valueOf(t.getString("Use")),t.getBoolean("Public"),t.getBoolean("Complete"),marks));
    }catch(IllegalArgumentException ignored){}
   }return d;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider p){
   var out=new ListTag();
   for(var entry:jobs.entrySet()){
    var j=entry.getValue();var t=new CompoundTag();t.putLong("Chunk",entry.getKey());t.putString("Town",j.town);
    if(j.patron!=null)t.putUUID("Patron",j.patron);if(j.worker!=null)t.putUUID("Worker",j.worker);
    t.putInt("Pay",j.pay);t.putString("Use",j.use.name());t.putBoolean("Public",j.municipal);t.putBoolean("Complete",j.complete);
    t.putLongArray("Placed",j.placed.stream().mapToLong(Long::longValue).toArray());out.add(t);
   }n.put("Work",out);return n;
  }
 }
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class Registration{
  @SubscribeEvent public static void register(RegisterEvent e){e.register(Registries.ITEM,LEDGER,()->new Item(new Item.Properties().stacksTo(1)));}
 }
 private static Data data(ServerLevel l){return l.getDataStorage().computeIfAbsent(Data.FACTORY,"godone_building_contracts");}
 private static Job job(ServerLevel l,BlockPos p){return data(l).jobs.get(new ChunkPos(p).toLong());}
 private static boolean local(ServerLevel l,ChunkPos c,String town){
  return l==l.getServer().overworld()&&!town.isBlank()&&SettlementMap.get(l).settlementAt(c).filter(town::equals).isPresent();
 }
 static boolean squadTaskAt(ServerLevel l,BlockPos target,UUID worker){
  var j=job(l,target);
  return j!=null&&!j.complete&&worker.equals(j.worker)&&local(l,new ChunkPos(target),j.town);
 }
 static boolean holdsListing(ServerLevel l,ChunkPos c){var j=data(l).jobs.get(c.toLong());return j!=null&&j.municipal&&!j.complete;}
 static boolean canPlace(ServerLevel l,BlockPos at,UUID builder){
  var j=job(l,at);return j!=null&&!j.complete&&builder.equals(j.worker)&&j.placed.size()<MAX_WORK_BLOCKS&&local(l,new ChunkPos(at),j.town);
 }
 static boolean canUndo(ServerLevel l,BlockPos at,UUID builder){
  var j=job(l,at);return j!=null&&!j.complete&&builder.equals(j.worker)&&j.placed.contains(at.asLong())&&local(l,new ChunkPos(at),j.town);
 }
 @SubscribeEvent(priority=EventPriority.LOWEST) public static void construction(BlockEvent.EntityPlaceEvent e){
  if(e.isCanceled()||!(e.getEntity() instanceof ServerPlayer p)||p.isCreative()||!(e.getLevel() instanceof ServerLevel l))return;
  if(e instanceof BlockEvent.EntityMultiPlaceEvent many){
   // A bed/door placed across a boundary must never give the builder rights in the neighboring plot.
   for(var snap:many.getReplacedBlockSnapshots()){
    var pos=snap.getPos();if(!new ChunkPos(e.getPos()).equals(new ChunkPos(pos))&&job(l,e.getPos())!=null){e.setCanceled(true);return;}
   }
   for(var snap:many.getReplacedBlockSnapshots())mark(l,p,snap.getPos());
  }else mark(l,p,e.getPos());
 }
 private static void mark(ServerLevel l,ServerPlayer p,BlockPos at){
  if(canPlace(l,at,p.getUUID())){job(l,at).placed.add(at.asLong());data(l).setDirty();}
 }
 @SubscribeEvent(priority=EventPriority.LOWEST) public static void undo(BlockEvent.BreakEvent e){
  if(!e.isCanceled()&&e.getLevel() instanceof ServerLevel l&&canUndo(l,e.getPos(),e.getPlayer().getUUID())){
   job(l,e.getPos()).placed.remove(e.getPos().asLong());data(l).setDirty();
  }
 }
 private static void say(ServerPlayer p,String t){p.displayClientMessage(Component.literal(t),true);}
 private static void explain(ServerPlayer p,String t){p.sendSystemMessage(Component.literal(t));}
 private static Item coin(){return BuiltInRegistries.ITEM.getOptional(PlayerStorefront.COIN).orElse(null);}
 private static boolean reward(ServerPlayer p,int amount){
  Item coin=coin();if(coin==null)return false;
  var original=p.getInventory().items;var next=new ArrayList<ItemStack>(original.size());
  for(var i:original)next.add(i.copy());
  for(var i:next)if(i.is(coin)){
   int n=Math.min(amount,i.getMaxStackSize()-i.getCount());i.grow(n);amount-=n;if(amount==0)break;
  }
  for(int i=0;i<next.size()&&amount>0;i++)if(next.get(i).isEmpty()){
   var shape=new ItemStack(coin);int n=Math.min(amount,shape.getMaxStackSize());next.set(i,new ItemStack(coin,n));amount-=n;
  }
  if(amount!=0)return false;
  for(int i=0;i<next.size();i++)p.getInventory().setItem(i,next.get(i));p.getInventory().setChanged();return true;
 }
 @SubscribeEvent(priority=EventPriority.HIGHEST) public static void interact(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator()||
    !LEDGER.equals(BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()))||!(e.getLevel() instanceof ServerLevel l)||l!=l.getServer().overworld())return;
  BlockPos at=e.getPos();var hit=p.pick(4.5,1,false);
  if(!(hit instanceof net.minecraft.world.phys.BlockHitResult h)||hit.getType()!=HitResult.Type.BLOCK||!h.getBlockPos().equals(at))return;
  e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);p.swing(e.getHand(),true);
  var chunk=new ChunkPos(at);var record=data(l);var curr=record.jobs.get(chunk.toLong());
  var off=p.getOffhandItem();Use use=off.is(Items.BOOK)||l.getBlockState(at).getBlock() instanceof BedBlock?Use.INN:Use.HOME;
  if(!p.isShiftKeyDown()){
   if(l.getBlockState(at).is(Blocks.LECTERN)){
    var hall=CivicHallRegistry.townAt(l,at,CivicHallRegistry.Desk.PROPERTY);
    if(hall.isEmpty()){say(p,"请到办事大厅的土地与委托柜台。");return;}
    int count=0;for(var x:record.jobs.entrySet())if(!x.getValue().complete&&x.getValue().worker==null&&
       hall.get().equals(x.getValue().town)&&PlayerLandRegistry.member(p,x.getValue().town)){
     var c=new ChunkPos(x.getKey());explain(p,"建房委托 "+c.x+","+c.z+" · "+x.getValue().pay+" 天使币");if(++count>=6)break;
    }if(count==0)say(p,"本阵营暂无公开建房委托。");return;
   }
   if(curr!=null&&!curr.complete)explain(p,"本区块委托："+(curr.worker==null?"公开招募":"已接单")+" · "+curr.pay+" 天使币 · "+(curr.use==Use.INN?"旅馆":"住宅"));
   var result=inspect(l,at,e.getFace(),use);
   report(p,use,result);return;
  }
  if(p.isCreative()){say(p,"建房委托和付款仅在生存模式使用。");return;}
  var plot=PlayerLandRegistry.at(l,chunk);
  if(plot==null||!local(l,chunk,plot.town())){say(p,"这里可检查房间；委托只能在已登记的住宅地块发布。");return;}
  if(curr!=null&&curr.complete){
   if(!curr.municipal&&p.getUUID().equals(plot.owner())&&coin()!=null&&off.is(coin()))curr=null;
   else {say(p,"这个委托已结清，不能重复领取。");return;}
  }
  if(curr==null){
   if(record.jobs.size()>=MAX_CONTRACTS&&!record.jobs.containsKey(chunk.toLong())){say(p,"委托簿已满。");return;}
   Item coin=coin();
   if(plot.owner()!=null&&p.getUUID().equals(plot.owner())&&coin!=null&&off.is(coin)){
    int n=Math.clamp(off.getCount(),1,64);off.shrink(n);p.getInventory().setChanged();
    record.jobs.put(chunk.toLong(),new Job(plot.town(),p.getUUID(),null,n,use,false,false,Set.of()));record.setDirty();
    say(p,"委托已挂牌。实付 "+n+" 天使币已托管，合格后交给接单人。");return;
   }
   if(plot.stage()==PlayerLandRegistry.Stage.OFFERED&&off.is(Items.PAPER)&&PlayerLandRegistry.member(p,plot.town())){
    int n=30;
    if(!PlayerLandRegistry.reserveCityFunds(l,plot.town(),n)){say(p,"城镇库款不足，不能发布市政委托。");return;}
    off.shrink(1);p.getInventory().setChanged();
    record.jobs.put(chunk.toLong(),new Job(plot.town(),null,null,n,Use.HOME,true,false,Set.of()));record.setDirty();
    say(p,"市政住宅委托已挂牌，城镇托管 "+n+" 天使币。");return;
   }
   say(p,"私人：业主副手拿天使币发布。市政：同阵营在挂牌地副手拿纸发布。");return;
  }
  if(curr.worker==null){
   if(p.getUUID().equals(curr.patron)){
    if(!off.isEmpty()||!reward(p,curr.pay)){say(p,"未撤单：请清空副手，并为退款留背包空间。");return;}
    record.jobs.remove(chunk.toLong());record.setDirty();say(p,"委托已撤，退回托管天使币。");return;
   }
   if(!off.isEmpty()||!PlayerLandRegistry.member(p,curr.town)){say(p,"同阵营且副手空手才能接单。");return;}
   record.jobs.put(chunk.toLong(),curr.accept(p.getUUID()));record.setDirty();
   say(p,"已接单。可以在该地块放置方块，并拆回自己刚放的方块。");return;
  }
  if(p.getUUID().equals(curr.worker)&&off.is(Items.PAPER)){
   curr.placed.clear();record.jobs.put(chunk.toLong(),curr.drop());record.setDirty();LifeSquad.taskFinished(l,p.getUUID(),at);
   say(p,"已退出委托。已施工方块留在现场，托管款没有支付，其他人可以接单。");return;
  }
  if(!p.getUUID().equals(curr.worker)||!off.isEmpty()){say(p,"由接单人清空副手，在室内检查后提交验收。");return;}
  if(curr.placed.size()<12){say(p,"尚未记录到这笔委托的新施工，不能把既有建筑报作新房。");return;}
  var inspection=inspectWork(l,at,e.getFace(),curr.use,curr.placed);var result=inspection.room();
  var mistakes=HouseInspectionRules.defects(curr.use,result);
  if(!mistakes.isEmpty()){report(p,curr.use,result);return;}
  if(inspection.workCount()<12){say(p,"这间客房或住宅本身还没有足够的新施工，不能拿其他位置的工程结账。");return;}
  if(!reward(p,curr.pay)){say(p,"验收合格，但背包放不下工钱，未结账。");return;}
  record.jobs.put(chunk.toLong(),curr.close());record.setDirty();LifeSquad.taskFinished(l,p.getUUID(),at);
  if(curr.municipal)PlayerLandRegistry.finishMunicipal(l,chunk,curr.town);
  say(p,"现场验收合格，收到 "+curr.pay+" 天使币。");
 }
 private static void report(ServerPlayer p,Use use,HouseInspectionRules.Survey s){
  var bad=HouseInspectionRules.defects(use,s);
  explain(p,(use==Use.INN?"旅馆客房":"住宅")+" · "+s.area()+" 格 · 床 "+s.beds()+" · 储物 "+s.storage()+
   " · 有顶 "+s.covered()+"/"+s.area()+" · 夜间有照明 "+s.illuminated()+"/"+s.area()+" · "+(bad.isEmpty()?"合格":String.join("；",bad)));
 }
 private static boolean floor(ServerLevel l,BlockPos p){return l.hasChunkAt(p)&&l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP);}
 private static boolean traversable(ServerLevel l,BlockPos p,boolean door){
  if(!floor(l,p))return false;
  var a=l.getBlockState(p);var b=l.getBlockState(p.above());
  if(a.getBlock() instanceof DoorBlock)return door&&operable(a,b);
  return a.getFluidState().isEmpty()&&b.getFluidState().isEmpty()&&a.getCollisionShape(l,p).isEmpty()&&b.getCollisionShape(l,p.above()).isEmpty();
 }
 private static boolean operable(BlockState lower,BlockState upper){
  return lower.getBlock() instanceof DoorBlock door&&HouseInspectionRules.usableDoor(door.type().canOpenByHand(),
   lower.getValue(DoorBlock.HALF)==DoubleBlockHalf.LOWER,
   upper.getBlock()==door&&upper.getValue(DoorBlock.HALF)==DoubleBlockHalf.UPPER&&
   upper.getValue(DoorBlock.FACING)==lower.getValue(DoorBlock.FACING));
 }
 private static boolean crosses(ServerLevel l,BlockPos from,BlockPos to){
  for(var point:List.of(from,to)){
   var state=l.getBlockState(point);if(!(state.getBlock() instanceof DoorBlock))continue;
   boolean facingX=state.getValue(DoorBlock.FACING).getAxis()==Direction.Axis.X;
   if(!HouseInspectionRules.doorAxis(facingX,to.getX()-from.getX(),to.getY()-from.getY(),to.getZ()-from.getZ()))return false;
  }
  return true;
 }
 private static boolean danger(BlockState b){
  return !b.getFluidState().isEmpty()||b.is(Blocks.FIRE)||b.is(Blocks.SOUL_FIRE)||b.is(Blocks.MAGMA_BLOCK)||
   b.is(Blocks.CACTUS)||b.is(Blocks.POWDER_SNOW)||b.is(BlockTags.CAMPFIRES)&&b.hasProperty(CampfireBlock.LIT)&&b.getValue(CampfireBlock.LIT);
 }
 private static BlockPos ceilingBlock(ServerLevel l,BlockPos p){
  for(int y=2;y<=8;y++){
   var a=p.above(y);var s=l.getBlockState(a);
   if(s.isFaceSturdy(l,a,Direction.DOWN)||s.is(Blocks.GLASS)||s.is(Blocks.TINTED_GLASS))return a;
  }return null;
 }
 private static boolean ceiling(ServerLevel l,BlockPos p){return ceilingBlock(l,p)!=null;}
 private static void related(ServerLevel l,ChunkPos chunk,BlockPos at,Set<Long> marked,Set<Long> connected){
  if(marked.contains(at.asLong())&&new ChunkPos(at).equals(chunk)&&!l.getBlockState(at).isAir())connected.add(at.asLong());
 }
 private static BlockPos start(ServerLevel l,BlockPos at,Direction face){
  var st=l.getBlockState(at);
  if(st.getBlock() instanceof BedBlock||st.getBlock() instanceof DoorBlock){
   var base=st.getBlock() instanceof DoorBlock&&st.getValue(DoorBlock.HALF)==DoubleBlockHalf.UPPER?at.below():at;
   for(var d:CARD){var v=base.relative(d);if(traversable(l,v,false)&&ceiling(l,v))return v;}
  }
  var seed=at.relative(face);
  if(traversable(l,seed,false))return seed;
  if(traversable(l,at.above(),false))return at.above();
  return null;
 }
 private record WorkSurvey(HouseInspectionRules.Survey room,int workCount){}
 static HouseInspectionRules.Survey inspect(ServerLevel l,BlockPos at,Direction face,Use use){
  return inspectWork(l,at,face,use,Set.of()).room();
 }
 private static WorkSurvey inspectWork(ServerLevel l,BlockPos at,Direction face,Use use,Set<Long> marked){
  var seed=start(l,at,face);
  if(seed==null||!new ChunkPos(seed).equals(new ChunkPos(at)))return new WorkSurvey(new HouseInspectionRules.Survey(0,0,0,0,0,0,false,false,false),0);
  Set<Long> connected=new HashSet<>();
  var origin=new ChunkPos(seed);var seen=new HashSet<BlockPos>();var doors=new HashSet<BlockPos>();
  var beds=new HashSet<BlockPos>();var store=new HashSet<BlockPos>();
  var q=new ArrayDeque<BlockPos>();q.add(seed);seen.add(seed);
  int count=0,covered=0,lit=0;boolean confined=true,hazard=false;
  while(!q.isEmpty()){
   var p=q.remove();if(++count>LIMIT_AREA){confined=false;break;}
   var roof=ceilingBlock(l,p);if(roof!=null)covered++;
   if(!marked.isEmpty()){
    if(roof!=null)related(l,origin,roof,marked,connected);
    related(l,origin,p.below(),marked,connected);
    if(!l.getBlockState(p).isAir())related(l,origin,p,marked,connected);
    if(!l.getBlockState(p.above()).isAir())related(l,origin,p.above(),marked,connected);
   }
   if(l.getBrightness(LightLayer.BLOCK,p)>=7)lit++;
   for(var side:CARD){
    var adj=p.relative(side);var b=l.getBlockState(adj);
    if(!marked.isEmpty()){
     related(l,origin,adj,marked,connected);related(l,origin,adj.above(),marked,connected);
    }
    hazard|=danger(b)||danger(l.getBlockState(adj.below()));
    if(b.getBlock() instanceof BedBlock){
     var head=b.getValue(BedBlock.PART)==BedPart.HEAD?adj:adj.relative(b.getValue(BedBlock.FACING));
     var other=head.relative(b.getValue(BedBlock.FACING).getOpposite());
     if(new ChunkPos(head).equals(origin)&&new ChunkPos(other).equals(origin)&&l.getBlockState(head).getBlock()==b.getBlock()&&
       l.getBlockState(other).getBlock()==b.getBlock()&&l.isEmptyBlock(head.above())&&l.isEmptyBlock(other.above()))beds.add(head);
     continue;
    }
    if(b.getBlock() instanceof BarrelBlock||b.getBlock() instanceof ChestBlock)store.add(adj);
    if(b.getBlock() instanceof DoorBlock&&b.getValue(DoorBlock.HALF)==DoubleBlockHalf.LOWER){
     if(operable(b,l.getBlockState(adj.above())))doors.add(adj);continue;
    }
    if(traversable(l,adj,false)){
     if(!new ChunkPos(adj).equals(origin)){confined=false;continue;}
     if(seen.add(adj))q.add(adj);
    }else if(b.isAir()&&l.isEmptyBlock(adj.above())&&!floor(l,adj))confined=false;
   }
  }
  boolean escape=false;
  for(var door:doors){
   var front=l.getBlockState(door).getValue(DoorBlock.FACING);
   for(var d:List.of(front,front.getOpposite())){
    var other=door.relative(d);var inward=door.relative(d.getOpposite());
    if(!seen.contains(inward)||seen.contains(other)||!traversable(l,other,true)||!crosses(l,door,other))continue;
    if(outside(l,other,seen)){escape=true;break;}
   }
   if(escape)break;
  }
  return new WorkSurvey(new HouseInspectionRules.Survey(count,covered,lit,beds.size(),store.size(),doors.size(),escape,confined,hazard),connected.size());
 }
 private static boolean outside(ServerLevel l,BlockPos from,Set<BlockPos> inside){
  var queue=new ArrayDeque<BlockPos>();var seen=new HashSet<BlockPos>();queue.add(from);seen.add(from);
  for(int i=0;i<220&&!queue.isEmpty();i++){
   var p=queue.remove();if(l.canSeeSky(p.above())&&!ceiling(l,p))return true;
   for(var d:CARD)for(int dy:new int[]{0,1,-1}){
    var n=p.relative(d).offset(0,dy,0);
    if(inside.contains(n)||!l.hasChunkAt(n)||!traversable(l,n,true)||seen.contains(n)||!crosses(l,p,n))continue;
    if(dy==1&&!l.getBlockState(p.above(2)).getCollisionShape(l,p.above(2)).isEmpty())continue;
    if(dy==-1&&!l.getBlockState(n.above(2)).getCollisionShape(l,n.above(2)).isEmpty())continue;
    seen.add(n);queue.add(n);
   }
  }return false;
 }
}

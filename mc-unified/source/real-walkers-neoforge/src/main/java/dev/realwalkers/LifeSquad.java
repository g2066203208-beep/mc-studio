package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import dev.realwalkers.territory.TownResidentDay;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** An invitation and a destination, not a leash. TownResidentDay still owns the resident. */
@EventBusSubscriber(modid="realwalkers")
public final class LifeSquad {
 static final ResourceLocation BOOK=ResourceLocation.fromNamespaceAndPath("realwalkers","life_squad_book");
 private static final int MAX_SQUADS=2048;
 private record Appointment(BlockPos at,long closes,UUID leisure,boolean task){}
 private record Member(UUID id,String name,UUID contract,long signedAt){}
 private record Offer(UUID member,long until){}
 private static final class Squad{
  final LinkedHashMap<UUID,Member> people=new LinkedHashMap<>();
  Appointment appointment;
  UUID registration;String title="",town="";long issued;Offer offer;
 }
 private static final class Data extends SavedData {
  static final Factory<Data> FACTORY=new Factory<>(Data::new,Data::load,null);
  final Map<UUID,Squad> groups=new HashMap<>();
  final Map<UUID,UUID> owners=new HashMap<>();
  static Data load(CompoundTag n,HolderLookup.Provider p){
   var d=new Data();
   for(var row:n.getList("Groups",Tag.TAG_COMPOUND)){
    if(d.groups.size()>=MAX_SQUADS)break;
    var t=(CompoundTag)row;if(!t.hasUUID("Host"))continue;
    UUID host=t.getUUID("Host");if(d.groups.containsKey(host))continue;var group=new Squad();
    if(t.hasUUID("Registration")&&!t.getString("City").isBlank()){
     group.registration=t.getUUID("Registration");group.title=clean(t.getString("Title"));group.town=clean(t.getString("City"));group.issued=t.getLong("Issued");
    }
    for(var val:t.getList("People",Tag.TAG_COMPOUND)){
     var m=(CompoundTag)val;if(!m.hasUUID("Id"))continue;var id=m.getUUID("Id");
     if(!LifeSquadRules.canJoin(host,id,group.people.keySet(),d.owners.keySet()))continue;
     group.people.put(id,new Member(id,clean(m.getString("Name")),group.registration!=null&&m.hasUUID("Contract")?m.getUUID("Contract"):null,m.getLong("Signed")));d.owners.put(id,host);
    }
    if(group.registration==null&&group.people.isEmpty())continue;
    if(group.registration!=null&&t.contains("At",Tag.TAG_LONG)&&t.getLong("Closes")>0&&(t.getBoolean("Task")||t.hasUUID("Leisure")))group.appointment=new Appointment(BlockPos.of(t.getLong("At")),t.getLong("Closes"),t.hasUUID("Leisure")?t.getUUID("Leisure"):null,t.getBoolean("Task"));
    d.groups.put(host,group);
   }return d;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider p){
   var out=new ListTag();
   groups.forEach((host,group)->{var t=new CompoundTag();t.putUUID("Host",host);
    if(group.registration!=null){t.putUUID("Registration",group.registration);t.putString("Title",group.title);t.putString("City",group.town);t.putLong("Issued",group.issued);}
    var people=new ListTag();for(var m:group.people.values()){var x=new CompoundTag();x.putUUID("Id",m.id);x.putString("Name",m.name);if(m.contract!=null){x.putUUID("Contract",m.contract);x.putLong("Signed",m.signedAt);}people.add(x);}
    t.put("People",people);if(group.appointment!=null){t.putLong("At",group.appointment.at.asLong());t.putLong("Closes",group.appointment.closes);t.putBoolean("Task",group.appointment.task);if(group.appointment.leisure!=null)t.putUUID("Leisure",group.appointment.leisure);}
    out.add(t);
   });n.put("Groups",out);return n;
  }
 }
 private static String clean(String name){return name.length()>80?name.substring(0,80):name;}
 private static Data data(ServerLevel l){return l.getServer().overworld().getDataStorage().computeIfAbsent(Data.FACTORY,"godone_life_squads");}
 private static boolean local(ServerLevel l){return l==l.getServer().overworld();}
 private static void say(ServerPlayer p,String s){p.sendSystemMessage(Component.literal(s));}
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class ItemsRegistration{
  @SubscribeEvent public static void items(RegisterEvent e){e.register(Registries.ITEM,BOOK,SquadBook::new);}
 }
 private static final class SquadBook extends Item {
  SquadBook(){super(new Properties().stacksTo(1));}
  @Override public Component getName(ItemStack i){return Component.literal("小队手册");}
  @Override public void appendHoverText(ItemStack stack,TooltipContext c,List<Component> rows,TooltipFlag f){
   rows.add(Component.literal("先在阵营办事大厅的登记柜台注册。"));
   rows.add(Component.literal("当面右键居民谈合同；副手拿书再右键同一人签约。"));
   rows.add(Component.literal("右键空气看名单；在自己接单的工地蹲下右键叫队友。"));
   rows.add(Component.literal("任务验收或收工后各自恢复日程；次日不必重签。"));
   rows.add(Component.literal("副手小队手册，主手拿建材，蹲下右键已签工匠托运。"));
   rows.add(Component.literal("工匠到岗后手持手册右键取材；也可空主手持副手手册退回。"));
  }
  @Override public InteractionResultHolder<ItemStack> use(Level l,net.minecraft.world.entity.player.Player p,InteractionHand h){
   var item=p.getItemInHand(h);if(h!=InteractionHand.MAIN_HAND||p.isSpectator())return InteractionResultHolder.pass(item);
   if(p instanceof ServerPlayer a){
    var d=data(a.serverLevel());var g=d.groups.get(a.getUUID());
    if(a.isShiftKeyDown()){if(g!=null&&g.appointment!=null){g.appointment=null;d.setDirty();say(a,"已取消集合，大家照原来的日程行动。");}else say(a,"没有待取消的约定。");}
    else roster(a,g);
   }return InteractionResultHolder.sidedSuccess(item,l.isClientSide());
  }
 }
 private static boolean book(ServerPlayer p){return BOOK.equals(BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()));}
 private static void roster(ServerPlayer p,Squad g){
  if(g==null||g.registration==null){say(p,"你还没有注册小队。拿手册蹲下右键办事大厅的登记柜台。");return;}
  int signed=(int)g.people.values().stream().filter(member->member.contract!=null).count();
  say(p,g.title+" "+(1+signed)+"/6 · 登记城镇 "+g.town);
  var l=p.getServer().overworld();
  for(var member:g.people.values()){
   String current=l.getEntity(member.id) instanceof Walker w?TownResidentDay.squadStatus(w):"暂不在附近，仍保留队籍";
   say(p,member.name+" · "+(member.contract==null?"旧队员，待补签":current));
  }
  if(g.appointment!=null&&g.appointment.closes>l.getGameTime())say(p,(g.appointment.task?"当前建房委托集合点：":"约玩地点：")+g.appointment.at.toShortString()+"。忙、累或没路的人不会硬赶。");
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void invite(PlayerInteractEvent.EntityInteract e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator()||p.isCreative()||!book(p)||
    !(e.getTarget() instanceof Walker w)||!local(p.serverLevel())||p.distanceToSqr(w)>16||!p.hasLineOfSight(w))return;
  e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
  var d=data(p.serverLevel());UUID host=p.getUUID(),id=w.getUUID();var g=d.groups.get(host);
  if(g==null||g.registration==null){say(p,"请先去办事大厅注册小队，不会在邀请时自动建队。");return;}
  var existing=g.people.get(id);
  if(existing!=null&&(existing.contract!=null||p.isShiftKeyDown())){
   if(p.isShiftKeyDown()){remove(d,host,id);say(p,w.getName().getString()+" 已离队，自己的住处和工作不变。");}
   else if(!TownResidentDay.canSocialize(w)){say(p,w.getName().getString()+"：“现在走不开，改天一起玩吧。” "+TownResidentDay.squadStatus(w));}
   else{
    BlockPos point=p.blockPosition();if(!safe(p.serverLevel(),point)){say(p,"站到附近干燥、能走的地方再约。");return;}
    if(g.appointment!=null&&g.appointment.closes>p.serverLevel().getGameTime()){
     say(p,"已有一个约定，手册蹲下右键空气可以先取消。");return;
    }
    g.appointment=new Appointment(point.immutable(),p.serverLevel().getGameTime()+620,id,false);d.setDirty();
    say(p,w.getName().getString()+"：“我现在有空，去旁边坐会儿吧。”");
   }
   return;
  }
  if(p.isShiftKeyDown()){say(p,"这位居民不在你的小队。");return;}
  String availability=TownResidentDay.squadInvite(w);
  if(!availability.isEmpty()){say(p,w.getName().getString()+"：“"+availability+"”");return;}
  if(d.owners.containsKey(id)&&!host.equals(d.owners.get(id))){say(p,w.getName().getString()+"：“我已经和别人组队了。”");return;}
  if(existing==null&&!LifeSquadRules.canJoin(host,id,g.people.keySet(),d.owners.keySet())){say(p,"队伍最多六人，已经满员。");return;}
  long now=p.serverLevel().getGameTime();String name=clean(w.getName().getString());
  if(!LifeSquadRules.offerMatches(g.offer==null?null:g.offer.member,id,g.offer==null?0:g.offer.until,now)){
   g.offer=new Offer(id,now+1200);
   say(p,name+"：“条款可以谈：我保留住所、工作、财物和休息权，约定去不去由排班和身体决定。你同意就副手拿一本书，当面再右键签字。”");
   return;
  }
  if(!p.getOffhandItem().is(Items.BOOK)){say(p,"副手拿空白书，再当面确认条款。");return;}
  UUID contract=UUID.randomUUID();var signed=contract(p,g,name,contract);
  var blank=p.getOffhandItem();
  if(blank.getCount()==1)p.setItemInHand(InteractionHand.OFF_HAND,signed);
  else if(p.getInventory().getFreeSlot()>=0&&p.getInventory().add(signed))blank.shrink(1);
  else{say(p,"背包没空位，合同没有签成，也没有消耗书。");return;}
  g.people.put(id,new Member(id,name,contract,now));d.owners.put(id,host);g.offer=null;d.setDirty();
  p.getInventory().setChanged();p.containerMenu.broadcastChanges();
  say(p,name+" 和你已签署合同，正式加入 "+g.title+"（含你最多六人）。");
 }
 private static ItemStack contract(ServerPlayer p,Squad g,String name,UUID no){
  var item=new ItemStack(Items.WRITTEN_BOOK);
  var text="队伍："+g.title+"\n登记："+g.town+"\n玩家签署："+p.getName().getString()+"\n队员签署："+name+"\n编号："+no.toString().substring(0,8);
  var terms="保留自己的家、工作、物品和休息。只在合适时段自愿同行，忙或累可拒绝。任一方可解除，旧合同不能恢复队籍。";
  item.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(Filterable.passThrough("小队成员合同"),name,0,
    List.of(Filterable.<Component>passThrough(Component.literal(text)),Filterable.<Component>passThrough(Component.literal(terms))),true));
  return item;
 }
 private static void register(ServerPlayer p,ServerLevel l,Data d,BlockPos at){
  if(p.isCreative()){say(p,"小队登记要在生存模式完成。");return;}
  var sight=p.pick(4.5,1,false);
  if(!(sight instanceof BlockHitResult h)||h.getType()!=HitResult.Type.BLOCK||!at.equals(h.getBlockPos()))return;
  String town=CivicHallRegistry.townAt(l,at,CivicHallRegistry.Desk.SQUAD).orElse("");
  if(town.isBlank()){say(p,"普通讲台不能注册，请去本城办事大厅的小队登记柜台。");return;}
  var g=d.groups.get(p.getUUID());
  if(g!=null&&g.registration!=null){say(p,"已经登记了 "+g.title+"，不用重复登记。");return;}
  if(g==null){if(d.groups.size()>=MAX_SQUADS){say(p,"城镇的小队登记已满。");return;}g=new Squad();}
  var title=p.getMainHandItem().get(DataComponents.CUSTOM_NAME);
  g.registration=UUID.randomUUID();g.issued=l.getGameTime();g.town=town;g.title=clean(title==null?p.getName().getString()+"的小队":title.getString());g.appointment=null;d.groups.put(p.getUUID(),g);
  d.setDirty();say(p,"已注册 "+g.title+"。下一步亲自找居民谈条款，副手带一本书当面签约。");
 }
 private static void remove(Data d,UUID host,UUID id){
  var g=d.groups.get(host);if(g==null)return;g.people.remove(id);d.owners.remove(id);if(g.appointment!=null&&id.equals(g.appointment.leisure))g.appointment=null;if(g.people.isEmpty()&&g.registration==null)d.groups.remove(host);d.setDirty();
 }
 @SubscribeEvent(priority=EventPriority.LOWEST) public static void death(LivingDeathEvent e){
  if(!e.isCanceled()&&e.getEntity() instanceof Walker w&&w.level() instanceof ServerLevel l&&w.getPersistentData().contains("GodoneTownDay")){
   var d=data(l);UUID host=d.owners.get(w.getUUID());if(host!=null)remove(d,host,w.getUUID());
  }
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void meeting(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator()||!p.isShiftKeyDown()||!book(p)||!local(p.serverLevel()))return;
  e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
  var l=p.serverLevel();var d=data(l);var g=d.groups.get(p.getUUID());var q=e.getPos().above();
  if(l.getBlockState(e.getPos()).is(Blocks.LECTERN)){register(p,l,d,e.getPos());return;}
  if(g==null||g.registration==null||g.people.values().stream().noneMatch(m->m.contract!=null)){say(p,"先注册，并和至少一名居民签约。");return;}
  if(e.getFace()!=Direction.UP||p.distanceToSqr(Vec3.atCenterOf(q))>36||!safe(l,q)){say(p,"选脚下附近、有落脚空间的地面。");return;}
  if(!HouseInspection.squadTaskAt(l,q,p.getUUID())){say(p,"只有你已接单、尚未结算的建房工地才能叫队友帮忙。平时要玩，就亲自去找队友。");return;}
  if(g.appointment!=null&&g.appointment.closes>l.getGameTime()){say(p,"已有一个约定，手册蹲下右键空气可以先取消。");return;}
  long tidal=Math.floorMod(l.getDayTime(),24000);
  if(tidal<650||tidal>=12300){say(p,"夜间不上工，工匠已收工。");return;}
  g.appointment=new Appointment(q.immutable(),l.getGameTime()+Math.min(LifeSquadRules.MAX_WAIT,12300-tidal),null,true);
  d.setDirty();say(p,"已在委托工地 "+q.toShortString()+" 发出帮工邀请。附近工匠须在上班日且任务合适，忙或累会拒绝。");
 }
 static boolean signed(ServerLevel l,UUID host,UUID member){
  if(!local(l))return false;
  var g=data(l).groups.get(host);
  return g!=null&&g.registration!=null&&g.people.get(member)!=null&&g.people.get(member).contract()!=null;
 }
 static boolean activeJob(ServerLevel l,UUID host,BlockPos near){
  var g=data(l).groups.get(host);var a=g==null?null:g.appointment;
  return a!=null&&a.task&&l.getGameTime()<a.closes&&a.at.closerThan(near,6)&&HouseInspection.squadTaskAt(l,a.at,host);
 }
 static void taskFinished(ServerLevel l,UUID host,BlockPos at){
  var d=data(l);var g=d.groups.get(host);
  if(g==null||g.appointment==null||!g.appointment.task||!new ChunkPos(g.appointment.at).equals(new ChunkPos(at)))return;
  g.appointment=null;d.setDirty();
  if(l.getPlayerByUUID(host) instanceof ServerPlayer p)say(p,"这次建房小队收工。队友恢复自己的日程，合同和队籍保留。");
 }
 @SubscribeEvent public static void clearAtNight(ServerTickEvent.Post e){
  var s=e.getServer();if(s.getTickCount()%40!=0)return;var l=s.overworld();
  long time=Math.floorMod(l.getDayTime(),24000);
  var d=data(l);for(var entry:d.groups.entrySet()){
   var g=entry.getValue();var a=g.appointment;if(a==null)continue;
   if(l.getGameTime()>=a.closes||a.task&&(time>=12300||time<650)){
    g.appointment=null;d.setDirty();var player=l.getPlayerByUUID(entry.getKey());
    if(player instanceof ServerPlayer p)say(p,"今天的集合结束。队友按自己的作息回家，队籍保留。");
   }
  }
 }
 private static boolean safe(ServerLevel l,BlockPos p){
  if(!l.isInWorldBounds(p)||!l.hasChunkAt(p))return false;
  var here=l.getBlockState(p);var above=l.getBlockState(p.above());var below=l.getBlockState(p.below());
  return here.getFluidState().isEmpty()&&above.getFluidState().isEmpty()&&here.isAir()&&above.isAir()&&
   below.isFaceSturdy(l,p.below(),Direction.UP)&&!below.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK);
 }
 /** Invoked by the living resident's scheduler. Does not acquire chunk tickets or mutate job/bed. */
 public static BlockPos rendezvous(ServerLevel l,Walker w,boolean leisure,boolean onShift,BlockPos ownWork){
  if((!leisure&&!onShift)||!local(l)||!w.isAlive()||w.isSleeping()||w.isUsingItem()||w.isPassenger()||w.isLawfullyRestrained()||w.isOnFire()||w.getHealth()<w.getMaxHealth()*.45f)return null;
  var d=data(l);UUID owner=d.owners.get(w.getUUID());if(owner==null)return null;
  var g=d.groups.get(owner);if(g==null||g.registration==null||g.appointment==null||g.people.get(w.getUUID())==null||g.people.get(w.getUUID()).contract==null)return null;var a=g.appointment;
  if(a.task){if(!onShift||!a.at.closerThan(ownWork,18)||!HouseInspection.squadTaskAt(l,a.at,owner))return null;}
  else if(!leisure||!w.getUUID().equals(a.leisure))return null;
  if(!LifeSquadRules.mayVisit(true,true,l.getGameTime(),a.closes,-1)||!a.at.closerToCenterThan(w.position(),48))return null;
  var host=l.getPlayerByUUID(owner);if(host==null||!a.at.closerToCenterThan(host.position(),40)||!l.hasChunkAt(a.at))return null;
  int i=0;for(var id:g.people.keySet()){if(id.equals(w.getUUID()))break;i++;}
  int[] offset=LifeSquadRules.slot(a.task?i:0);
  if(!a.task){
   for(int dy:new int[]{0,1,-1}){var q=a.at.offset(offset[0],dy,offset[1]);if(safe(l,q))return q;}
   return null;
  }
  // Resolve every signed slot in the same order, so a snowy/blocked square doesn't
  // strand the whole crew or make two helpers target the same alternate square.
  var claimed=new HashSet<BlockPos>();
  for(int ordinal=0;ordinal<=i;ordinal++){
   var first=LifeSquadRules.slot(ordinal);
   BlockPos selected=null;
   outer:for(int[] delta:new int[][]{first,{0,0},{0,2},{0,-2},{2,0},{-2,0},{1,1},{-1,1},{1,-1},{-1,-1},{3,0},{-3,0},{0,3},{0,-3}}){
    for(int dy:new int[]{0,1,-1}){
     var q=a.at.offset(delta[0],dy,delta[1]);
     if(!claimed.contains(q)&&safe(l,q)){selected=q;break outer;}
    }
   }
   if(selected!=null)claimed.add(selected);
   if(ordinal==i)return selected;
  }
  return null;
 }
}

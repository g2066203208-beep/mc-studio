package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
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

/** An invitation and a destination, not a leash. TownResidentDay still owns the resident. */
@EventBusSubscriber(modid="realwalkers")
public final class LifeSquad {
 static final ResourceLocation BOOK=ResourceLocation.fromNamespaceAndPath("realwalkers","life_squad_book");
 private static final int MAX_SQUADS=2048;
 private record Appointment(BlockPos at,long closes){}
 private record Member(UUID id,String name){}
 private static final class Squad{
  final LinkedHashMap<UUID,Member> people=new LinkedHashMap<>();
  Appointment appointment;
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
    for(var val:t.getList("People",Tag.TAG_COMPOUND)){
     var m=(CompoundTag)val;if(!m.hasUUID("Id"))continue;var id=m.getUUID("Id");
     if(!LifeSquadRules.canJoin(host,id,group.people.keySet(),d.owners.keySet()))continue;
     group.people.put(id,new Member(id,clean(m.getString("Name"))));d.owners.put(id,host);
    }
    if(group.people.isEmpty())continue;
    if(t.contains("At",Tag.TAG_LONG)&&t.getLong("Closes")>0)group.appointment=new Appointment(BlockPos.of(t.getLong("At")),t.getLong("Closes"));
    d.groups.put(host,group);
   }return d;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider p){
   var out=new ListTag();
   groups.forEach((host,group)->{var t=new CompoundTag();t.putUUID("Host",host);
    var people=new ListTag();for(var m:group.people.values()){var x=new CompoundTag();x.putUUID("Id",m.id);x.putString("Name",m.name);people.add(x);}
    t.put("People",people);if(group.appointment!=null){t.putLong("At",group.appointment.at.asLong());t.putLong("Closes",group.appointment.closes);}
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
   rows.add(Component.literal("右键居民邀请；蹲下右键队友解约。"));
   rows.add(Component.literal("右键空气看名单；蹲下右键地面相约傍晚集合。"));
   rows.add(Component.literal("蹲下右键空气取消集合；最多六人，含自己。"));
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
  say(p,"小队 "+(g==null?1:1+g.people.size())+"/6 · "+p.getName().getString());
  if(g==null)return;var l=p.getServer().overworld();
  for(var member:g.people.values()){
   String current=l.getEntity(member.id) instanceof Walker w?TownResidentDay.squadStatus(w):"暂不在附近，仍保留队籍";
   say(p,member.name+" · "+current);
  }
  if(g.appointment!=null&&g.appointment.closes>l.getGameTime())say(p,"傍晚集合点："+g.appointment.at.toShortString()+"。有工作、危情或没路时不会硬赶。");
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void invite(PlayerInteractEvent.EntityInteract e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator()||!book(p)||
    !(e.getTarget() instanceof Walker w)||!local(p.serverLevel())||p.distanceToSqr(w)>16||!p.hasLineOfSight(w))return;
  e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
  var d=data(p.serverLevel());UUID host=p.getUUID(),id=w.getUUID();var g=d.groups.get(host);
  if(g!=null&&g.people.containsKey(id)){
   if(p.isShiftKeyDown()){remove(d,host,id);say(p,w.getName().getString()+" 已离队，自己的住处和工作不变。");}
   else say(p,w.getName().getString()+" · "+TownResidentDay.squadStatus(w)+"。");
   return;
  }
  if(p.isShiftKeyDown()){say(p,"这位居民不在你的小队。");return;}
  String availability=TownResidentDay.squadInvite(w);
  if(!availability.isEmpty()){say(p,w.getName().getString()+"：“"+availability+"”");return;}
  if(d.owners.containsKey(id)){say(p,w.getName().getString()+"：“我已经和别人组队了。”");return;}
  if(g==null){if(d.groups.size()>=MAX_SQUADS){say(p,"小队登记已满。");return;}g=new Squad();}
  if(!LifeSquadRules.canJoin(host,id,g.people.keySet(),d.owners.keySet())){say(p,"队伍最多六人，已经满员。");return;}
  String name=clean(w.getName().getString());g.people.put(id,new Member(id,name));d.owners.put(id,host);d.groups.put(host,g);d.setDirty();
  say(p,name+"：“可以。平时我还得过自己的日子，有事约傍晚见。” "+(g.people.size()+1)+"/6");
 }
 private static void remove(Data d,UUID host,UUID id){
  var g=d.groups.get(host);if(g==null)return;g.people.remove(id);d.owners.remove(id);if(g.people.isEmpty())d.groups.remove(host);d.setDirty();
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
  if(g==null||g.people.isEmpty()){say(p,"先找愿意入队的居民。");return;}
  if(e.getFace()!=Direction.UP||p.distanceToSqr(Vec3.atCenterOf(q))>36||!safe(l,q)){say(p,"选脚下附近、有落脚空间的地面。");return;}
  if(g.appointment!=null&&g.appointment.closes>l.getGameTime()&&g.appointment.at.equals(q)){say(p,"已约好在这里见，不重复登记。");return;}
  g.appointment=new Appointment(q.immutable(),l.getGameTime()+LifeSquadRules.MAX_WAIT);
  d.setDirty();say(p,"已约傍晚在 "+q.toShortString()+" 集合。不催工作、不传送，走不到的人会照常安排自己的时间。");
 }
 private static boolean safe(ServerLevel l,BlockPos p){
  if(!l.isInWorldBounds(p)||!l.hasChunkAt(p))return false;
  var here=l.getBlockState(p);var above=l.getBlockState(p.above());var below=l.getBlockState(p.below());
  return here.getFluidState().isEmpty()&&above.getFluidState().isEmpty()&&here.isAir()&&above.isAir()&&
   below.isFaceSturdy(l,p.below(),Direction.UP)&&!below.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK);
 }
 /** Invoked by the living resident's scheduler. Does not acquire chunk tickets or mutate job/bed. */
 public static BlockPos rendezvous(ServerLevel l,Walker w,boolean evening){
  if(!evening||!local(l)||!w.isAlive()||w.isSleeping()||w.isUsingItem()||w.isPassenger()||w.isLawfullyRestrained()||w.isOnFire()||w.getHealth()<w.getMaxHealth()*.45f)return null;
  var d=data(l);UUID owner=d.owners.get(w.getUUID());if(owner==null)return null;
  var g=d.groups.get(owner);if(g==null||g.appointment==null)return null;var a=g.appointment;
  if(!LifeSquadRules.mayVisit(true,true,l.getGameTime(),a.closes,-1)||!a.at.closerToCenterThan(w.position(),48))return null;
  var host=l.getPlayerByUUID(owner);if(host==null||!a.at.closerToCenterThan(host.position(),40)||!l.hasChunkAt(a.at))return null;
  int i=0;for(var id:g.people.keySet()){if(id.equals(w.getUUID()))break;i++;}
  int[] offset=LifeSquadRules.slot(i);
  for(int dy:new int[]{0,1,-1}){var q=a.at.offset(offset[0],dy,offset[1]);if(safe(l,q))return q;}
  return null;
 }
}

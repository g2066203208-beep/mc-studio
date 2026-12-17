package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.fml.ModList;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Fictional homicide enquiries in registered settlements, not a roster-based arrest. */
@EventBusSubscriber(modid="realwalkers")
public final class DetectiveCases {
 public static final ResourceLocation BOOK=ResourceLocation.fromNamespaceAndPath("realwalkers","detective_notebook");
 private static final String ACTIVE="GodoneNotebookCase",INCIDENT="GodoneForensicIncident",TOKEN="GodoneForensicSeal";
 private static final int CASES_LIMIT=1024,CASES_PER_TOWN=8;
 private static final long MAX_AGE=24000*7L;
 record File(UUID id,UUID body,String victim,String town,BlockPos scene,long at,
             UUID suspect,String suspectName,UUID witness,String witnessName,UUID sample,UUID assembly,UUID solvedBy,BlockPos custody){
  boolean closed(){return solvedBy!=null;}
  File withAssembly(UUID part){return new File(id,body,victim,town,scene,at,suspect,suspectName,witness,witnessName,sample,part,solvedBy,custody);}
  File close(UUID who,BlockPos location){return new File(id,body,victim,town,scene,at,suspect,suspectName,witness,witnessName,sample,assembly,who,location.immutable());}
 }
 private static final String FALSE_CASE="GodoneAccusationCase",FALSE_TARGET="GodoneAccusationTarget";
 private record Allegation(UUID accused,String name){}
 private record Exam(UUID player,BlockPos part,UUID identity,long end){}
 private record Interview(UUID player,UUID incident,UUID witness,long end){}
 private static final Map<net.minecraft.server.MinecraftServer,Map<UUID,Exam>> EXAMS=new WeakHashMap<>();
 private static final Map<net.minecraft.server.MinecraftServer,Map<UUID,Interview>> TALKS=new WeakHashMap<>();
 private record Work(UUID handler,UUID incident,boolean body,boolean testimony,UUID selected){
  Work examined(){return new Work(handler,incident,true,testimony,selected);}
  Work heard(){return new Work(handler,incident,body,true,selected);}
  Work chose(UUID candidate){return new Work(handler,incident,body,testimony,candidate);}
 }
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class Registration{
  @SubscribeEvent public static void items(RegisterEvent e){e.register(Registries.ITEM,BOOK,()->new Notebook(new Item.Properties().stacksTo(1)));}
 }
 private static final class Notebook extends Item{
  Notebook(Properties properties){super(properties);}
  @Override public UseAnim getUseAnimation(ItemStack s){return UseAnim.SPYGLASS;}
  @Override public int getUseDuration(ItemStack s,net.minecraft.world.entity.LivingEntity user){return 51;}
 }
 private static boolean works(ServerLevel l){return l==l.getServer().overworld()&&l.getServer().isSameThread();}
 static boolean sable(){return ModList.get().isLoaded("sable")&&ModList.get().isLoaded("sable_player_ragdoll");}
 private static boolean notebook(ItemStack i){return !i.isEmpty()&&BOOK.equals(BuiltInRegistries.ITEM.getKey(i.getItem()));}
 private static CompoundTag tag(ItemStack i){return i.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();}
 private static Data data(ServerLevel l){return l.getDataStorage().computeIfAbsent(Data.FACTORY,"godone_detective_cases");}
 private static boolean latest(ServerLevel l,File f){return !f.closed()&&l.getGameTime()-f.at<MAX_AGE;}
 static boolean sceneOpen(ServerLevel l,UUID id){var f=data(l).files.get(id);return f!=null&&latest(l,f);}
 public static int count(ServerLevel l){return works(l)?data(l).files.size():0;}
 private static String district(ServerLevel l,BlockPos p){return WantedWarrants.location(l,p);}
 @SubscribeEvent(priority=EventPriority.LOWEST) public static void death(LivingDeathEvent e){
  if(!(e.getEntity() instanceof Walker victim)||!(victim.level() instanceof ServerLevel l)||!works(l)||!sable())return;
  if(!(e.getSource().getEntity() instanceof net.minecraft.world.entity.LivingEntity culprit)||culprit==victim||
      (!(culprit instanceof Walker)&&!(culprit instanceof ServerPlayer))||culprit.isSpectator())return;
  if(culprit instanceof ServerPlayer p&&p.isCreative())return;
  record(l,victim,culprit,e.getSource());
 }
 static boolean record(ServerLevel l,Walker victim,net.minecraft.world.entity.LivingEntity culprit,net.minecraft.world.damagesource.DamageSource damage){
  if(!works(l)||victim.level()!=l||culprit.level()!=l||victim.isAlive()||victim==culprit)return false;
  String town=district(l,victim.blockPosition());
  if(town.isBlank()||!town.equals(district(l,culprit.blockPosition())))return false;
  var d=data(l);
  if(d.files.values().stream().anyMatch(q->q.body.equals(victim.getUUID())&&latest(l,q)))return false;
  if(d.files.values().stream().filter(q->q.town.equals(town)&&latest(l,q)).count()>=CASES_PER_TOWN)return false;
  if(d.files.size()>=CASES_LIMIT){
   var old=d.files.values().stream().filter(q->!q.closed()&&!latest(l,q)).findFirst().orElse(null);
   if(old==null)return false;
   d.files.remove(old.id);d.allegations.remove(old.id);d.work.values().removeIf(q->q.incident.equals(old.id));
  }
  long now=l.getGameTime();var id=UUID.randomUUID();var sample=UUID.randomUUID();
  // A statement is recorded only for actual, independent witnesses with line of sight to both actors.
  var witness=l.getEntitiesOfClass(Walker.class,victim.getBoundingBox().inflate(11,3,11),q->
     q!=victim&&q!=culprit&&q.isAlive()&&!q.isSleeping()&&town.equals(district(l,q.blockPosition()))&&
     CitySafety.canSee(q,culprit,true)&&CitySafety.canSee(q,victim,false)).stream()
      .min(Comparator.comparingDouble(q->q.distanceToSqr(victim))).orElse(null);
  var file=new File(id,victim.getUUID(),victim.getDisplayName().getString(),town,victim.blockPosition().immutable(),now,
    culprit.getUUID(),culprit.getDisplayName().getString(),witness==null?null:witness.getUUID(),witness==null?"":witness.getDisplayName().getString(),
    sample,null,null,null);
  var item=new ItemStack(Items.STRING);
  item.set(DataComponents.CUSTOM_NAME,Component.literal("现场封存线索 · "+shortId(id)));
  CustomData.update(DataComponents.CUSTOM_DATA,item,t->{t.putUUID(INCIDENT,id);t.putUUID(TOKEN,sample);});
  var drop=new ItemEntity(l,victim.getX(),victim.getY()+.2,victim.getZ(),item);
  drop.setPickUpDelay(18);drop.setUnlimitedLifetime();
  if(!l.addFreshEntity(drop))return false;
  d.files.put(id,file);d.setDirty();ForensicTrail.capture(l,id,victim,culprit,damage);DetectiveSceneMarks.begin(l,id,victim.blockPosition());
  // Refer to the native Sable body if one already exists; otherwise bind the
  // Sable-created physics corpse to this recorded real death, not to a fake player.
  try{
   var assembly=DetectiveSableBridge.bindCorpse(l,victim);
   if(assembly!=null){d.files.put(id,file.withAssembly(assembly));d.setDirty();}
  }catch(LinkageError incompatible){/* Core Godone remains usable without the optional mod. */}
  System.out.println("GODONE_DETECTIVE_OPEN case="+shortId(id)+" witness="+(witness!=null));
  return true;
 }
 private static File current(ServerPlayer p,ItemStack book){
  var t=tag(book);if(!t.hasUUID(ACTIVE))return null;return data(p.serverLevel()).files.get(t.getUUID(ACTIVE));
 }
 private static Work note(Data d,ServerPlayer p,File f){
  var w=d.work.get(p.getUUID());return w!=null&&w.incident.equals(f.id)?w:new Work(p.getUUID(),f.id,false,false,null);
 }
 private static void save(Data d,Work work){d.work.put(work.handler,work);d.setDirty();}
 private static boolean eligible(ServerPlayer p){return p.isAlive()&&!p.isSpectator()&&works(p.serverLevel());}
 @SubscribeEvent(priority=EventPriority.HIGH) public static void blocks(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||!eligible(p)||!notebook(p.getMainHandItem()))return;
  var l=p.serverLevel();var book=p.getMainHandItem();var pos=e.getPos();
  if(sable()){
   try{
    var body=DetectiveSableBridge.bodyAt(p,pos);
    if(body!=null){
     UUID victim=find(l,body.assembly())!=null?body.assembly():body.source();
     accept(e);
     var target=find(l,victim);
     if(target==null){say(p,"这是倒地身体，未找到对应的死亡案。");return;}
     if(EXAMS.computeIfAbsent(l.getServer(),k->new HashMap<>()).containsKey(p.getUUID()))return;
     EXAMS.get(l.getServer()).put(p.getUUID(),new Exam(p.getUUID(),pos.immutable(),victim,l.getGameTime()+37));
     p.startUsingItem(InteractionHand.MAIN_HAND);
     l.playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.SPYGLASS_USE,net.minecraft.sounds.SoundSource.PLAYERS,.5f,1.05f);
     say(p,"保持瞄准身体，正在勘验……");return;
    }
   }catch(LinkageError incompatible){say(p,"Sable 尸体接口不兼容，未采集记录。");}
  }
  if(!pos.closerToCenterThan(p.position(),4.5))return;
  var f=current(p,book);
  if(f!=null&&l.getBlockEntity(pos) instanceof BarrelBlockEntity b&&atOffice(l,f.town,pos)){
   accept(e);
   if(!p.isShiftKeyDown()){report(p,f);reviewAllegation(p,f);return;}
   if(p.getOffhandItem().is(Items.PAPER)&&tag(p.getOffhandItem()).hasUUID(FALSE_CASE)){
    submitAllegation(p,f,b);return;
   }
   if(latest(l,f)&&note(data(l),p,f).body&&ForensicTrail.matchingWeapon(l,f.id,p.getOffhandItem())){
    for(int i=0;i<b.getContainerSize();i++)if(b.getItem(i).isEmpty()){
     var weapon=p.getOffhandItem().copy();p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
     b.setItem(i,weapon);b.setChanged();p.getInventory().setChanged();p.swing(InteractionHand.OFF_HAND,true);
     ForensicTrail.seal(l,f.id);say(p,"已把与案号匹配的实物凶器交进证物桶。");return;
    }
    say(p,"证物桶已满，凶器仍在你手里。");return;
   }
   fileReport(p,f,b);return;
  }
  if(f!=null){accept(e);report(p,f);return;}
  if(l.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.LECTERN)||
    l.getBlockEntity(pos) instanceof BarrelBlockEntity){
   var town=district(l,pos);
   if(atOffice(l,town,pos)){
    accept(e);
    var count=data(l).files.values().stream().filter(c->c.town.equals(town)&&latest(l,c)).count();
    say(p,"警局：未结案件 "+count+" 件。手持案卷右键真实尸体开始勘验。");
   }
  }
 }
 private static File find(ServerLevel l,UUID victim){
  return victim==null?null:data(l).files.values().stream().filter(c->(c.body.equals(victim)||victim.equals(c.assembly))&&latest(l,c))
     .max(Comparator.comparingLong(File::at)).orElse(null);
 }
 static void inspect(ServerPlayer p,ItemStack book,UUID victim){
  var l=p.serverLevel();var d=data(l);var file=find(l,victim);
  if(file==null){say(p,"没有与这具 Sable 身体匹配的死亡案。倒地不等于死亡。");return;}
  CustomData.update(DataComponents.CUSTOM_DATA,book,t->t.putUUID(ACTIVE,file.id));
  save(d,note(d,p,file).examined());p.getInventory().setChanged();
  say(p,"案号 "+shortId(file.id)+" · "+file.victim+" · "+ForensicTrail.description(l,file.id));
 }
 @SubscribeEvent(priority=EventPriority.HIGHEST) public static void draftAllegation(PlayerInteractEvent.EntityInteract e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||!eligible(p)||
    p.isCreative()||!p.isShiftKeyDown()||!p.getMainHandItem().is(Items.PAPER)||!notebook(p.getOffhandItem())||
    !(e.getTarget() instanceof Walker target)||!target.isAlive()||p.distanceToSqr(target)>20.25||!p.hasLineOfSight(target))return;
  var l=p.serverLevel();var f=current(p,p.getOffhandItem());
  if(f==null||!latest(l,f)||!f.town.equals(district(l,target.blockPosition())))return;
  e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
  if(!f.suspect.equals(p.getUUID())){say(p,"只有这起案件的凶手能使用栽赃玩法。");return;}
  if(data(l).allegations.containsKey(f.id)){say(p,"这个案件已经收到一份指认书。");return;}
  if(p.getMainHandItem().getCount()!=1||tag(p.getMainHandItem()).hasUUID(FALSE_CASE)){
   say(p,"主手拿一张新的纸，用副手案卷绑定案号。");return;
  }
  var paper=p.getMainHandItem();UUID accused=target.getUUID();String name=target.getDisplayName().getString();
  CustomData.update(DataComponents.CUSTOM_DATA,paper,n->{n.putUUID(FALSE_CASE,f.id);n.putUUID(FALSE_TARGET,accused);n.putString("GodoneAccusedName",name);});
  paper.set(DataComponents.CUSTOM_NAME,Component.literal("指认书 · "+name));
  p.getInventory().setChanged();p.swing(e.getHand(),true);
  l.playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN,net.minecraft.sounds.SoundSource.PLAYERS,.75f,1f);
  say(p,"已写指认书。把它换到副手，主手拿案卷，蹲下交到警局证物桶。");
 }
 private static void submitAllegation(ServerPlayer p,File f,BarrelBlockEntity locker){
  var l=p.serverLevel();var d=data(l);var paper=p.getOffhandItem();var n=tag(paper);
  if(!latest(l,f)||!f.suspect.equals(p.getUUID())||p.isCreative()||paper.getCount()!=1||
    !n.hasUUID(FALSE_CASE)||!f.id.equals(n.getUUID(FALSE_CASE))||!n.hasUUID(FALSE_TARGET)||
    f.suspect.equals(n.getUUID(FALSE_TARGET))||d.allegations.containsKey(f.id)){
   say(p,"指认书未被受理，仍在你手中。");return;
  }
  for(int i=0;i<locker.getContainerSize();i++)if(locker.getItem(i).isEmpty()){
   locker.setItem(i,paper.copy());p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);locker.setChanged();p.getInventory().setChanged();
   d.allegations.put(f.id,new Allegation(n.getUUID(FALSE_TARGET),n.getString("GodoneAccusedName")));d.setDirty();
   p.swing(InteractionHand.OFF_HAND,true);
   l.playSound(null,locker.getBlockPos(),net.minecraft.sounds.SoundEvents.BARREL_OPEN,
     net.minecraft.sounds.SoundSource.BLOCKS,.65f,1f);
   say(p,"指认书已入柜，记录为待核线索。");return;
  }
  say(p,"证物桶已满，指认书仍在你手中。");
 }
 private static void reviewAllegation(ServerPlayer p,File f){
  var d=data(p.serverLevel());var claim=d.allegations.get(f.id);if(claim==null)return;
  var work=note(d,p,f);
  String detail=work.testimony&&!claim.accused.equals(f.suspect)
    ?"与独立目击证词矛盾，不作结案依据。":"仍待核对，不能据此抓捕。";
  p.sendSystemMessage(Component.literal("案号 "+shortId(f.id)+" · 指认书指向 "+claim.name+"。"+detail));
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void person(PlayerInteractEvent.EntityInteract e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||!eligible(p)||
    !notebook(p.getMainHandItem())||!(e.getTarget() instanceof net.minecraft.world.entity.LivingEntity target)||
    target==p||!target.isAlive()||p.distanceToSqr(target)>20.25||!p.hasLineOfSight(target))return;
  var l=p.serverLevel();var file=current(p,p.getMainHandItem());if(file==null||!latest(l,file)||!file.town.equals(district(l,target.blockPosition())))return;
  e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
  var d=data(l);var work=note(d,p,file);
  if(!work.body){say(p,"先勘验该案尸体。");return;}
  if(p.isShiftKeyDown()){
   save(d,work.chose(target.getUUID()));
   say(p,"已暂记嫌疑人："+target.getDisplayName().getString()+"。这不会触发通缉或抓捕。");return;
  }
  if(file.witness!=null&&file.witness.equals(target.getUUID())){
   if(target instanceof Walker w){w.getLookControl().setLookAt(p,35,35);w.swing(InteractionHand.MAIN_HAND);}
   p.swing(InteractionHand.MAIN_HAND,true);
   TALKS.computeIfAbsent(l.getServer(),k->new HashMap<>()).putIfAbsent(p.getUUID(),new Interview(p.getUUID(),file.id,target.getUUID(),l.getGameTime()+20));
   say(p,file.witnessName+"转向你，准备说明情况。");
  }else say(p,target.getDisplayName().getString()+"：我没有亲眼看到这件事。");
 }
 @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){
  var server=e.getServer();if(server.getTickCount()%4!=0)return;var l=server.overworld();long now=l.getGameTime();
  var exam=EXAMS.get(server);
  if(server.getTickCount()%12==0&&sable()&&!l.players().isEmpty()){
   var active=data(l).files.values().stream().filter(f->latest(l,f)&&f.assembly!=null)
      .filter(f->l.players().stream().anyMatch(p->f.scene.closerToCenterThan(p.position(),96))).limit(12).toList();
   if(!active.isEmpty())try{
    var positions=DetectiveSableBridge.torsos(l,active.stream().map(File::assembly).collect(java.util.stream.Collectors.toSet()));
    for(var f:active)if(positions.containsKey(f.assembly)){
     var at=positions.get(f.assembly);ForensicTrail.observe(l,f.id,at);DetectiveSceneMarks.follow(l,f.id,at);
    }
   }catch(LinkageError ignored){}
  }
  if(exam!=null)for(var it=exam.values().iterator();it.hasNext();){
   var q=it.next();var p=server.getPlayerList().getPlayer(q.player);
   if(p==null||p.level()!=l||!eligible(p)||!notebook(p.getMainHandItem())){it.remove();continue;}
   UUID current=null;try{if(sable()){
    var match=DetectiveSableBridge.bodyAt(p,q.part);
    if(match!=null)current=q.identity.equals(match.assembly())?match.assembly():match.source();
   }}catch(LinkageError ignored){}
   if(!q.identity.equals(current)||!p.isUsingItem()){
    p.stopUsingItem();say(p,"勘验中断。靠近并重新对准尸体。");it.remove();continue;
   }
   if(now>=q.end){
    var record=find(l,q.identity);
    if(record!=null)try{
     var view=DetectiveSableBridge.bodyAt(p,q.part);
     if(view!=null)ForensicTrail.observe(l,record.id,view.world());
    }catch(LinkageError ignored){}
    inspect(p,p.getMainHandItem(),q.identity);p.stopUsingItem();p.swing(InteractionHand.MAIN_HAND,true);it.remove();
   }
  }
  var talk=TALKS.get(server);
  if(talk!=null)for(var it=talk.values().iterator();it.hasNext();){
   var q=it.next();if(now<q.end)continue;it.remove();
   var p=server.getPlayerList().getPlayer(q.player);var entity=l.getEntity(q.witness);
   if(p==null||p.level()!=l||!eligible(p)||!(entity instanceof Walker w)||!w.isAlive()||p.distanceToSqr(w)>20.25||!p.hasLineOfSight(w))continue;
   var f=current(p,p.getMainHandItem());
   if(f==null||!f.id.equals(q.incident)||!latest(l,f))continue;
   var d=data(l);save(d,note(d,p,f).heard());
   l.playSound(null,w.blockPosition(),net.minecraft.sounds.SoundEvents.VILLAGER_AMBIENT,net.minecraft.sounds.SoundSource.NEUTRAL,.32f,.85f);
   say(p,f.witnessName+"：我当时看到了 "+f.suspectName+"。证词已记录。");
  }
 }
 @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppingEvent e){
  EXAMS.remove(e.getServer());TALKS.remove(e.getServer());
 }
 static boolean atOffice(ServerLevel l,String town,BlockPos at){
  if(town==null||town.isBlank()||!town.equals(district(l,at)))return false;
  var station=JusticePrecinct.get(l).sites.get(town);
  // The record can only be sealed near the town's verified police office, not an arbitrary barrel.
  return station!=null&&station.office().distSqr(at)<=36&&Math.abs(station.office().getY()-at.getY())<=2;
 }
 private static int exhibit(ServerPlayer p,File f){
  var bag=p.getInventory().items;
  for(int i=0;i<bag.size();i++){
   var item=bag.get(i);if(!item.is(Items.STRING)||item.getCount()!=1)continue;
   var t=tag(item);
   if(t.hasUUID(INCIDENT)&&t.hasUUID(TOKEN)&&f.id.equals(t.getUUID(INCIDENT))&&f.sample.equals(t.getUUID(TOKEN)))return i;
  }
  return -1;
 }
 private static void fileReport(ServerPlayer p,File f,BarrelBlockEntity locker){
  var l=p.serverLevel();var d=data(l);if(!latest(l,f)){say(p,"此案已结案或超出受理期限。");return;}
  var w=note(d,p,f);
  var hand=p.getOffhandItem();var contents=tag(hand);
  boolean carrying=hand.is(Items.STRING)&&hand.getCount()==1&&contents.hasUUID(INCIDENT)&&contents.hasUUID(TOKEN)&&
    f.id.equals(contents.getUUID(INCIDENT))&&f.sample.equals(contents.getUUID(TOKEN));
  var result=DetectiveEvidenceGate.evaluate(w.body,w.testimony?f.witness:null,w.testimony?f.suspect:null,w.selected,carrying);
  if(result!=DetectiveEvidenceGate.Verdict.FILEABLE){say(p,switch(result){
   case NO_BODY->"不能结案：缺原生尸体勘验。";case NO_WITNESS->"不能结案：缺独立目击证词。";
   case WRONG_SUSPECT->"不能结案：嫌疑人和证词不一致，核对后重报。";default->"不能结案：把这个案号的实物线索拿到副手。";
  });return;}
  int vacant=-1;for(int i=0;i<locker.getContainerSize();i++)if(locker.getItem(i).isEmpty()){vacant=i;break;}
  if(vacant<0){say(p,"证物桶已满，证物仍在你副手。");return;}
  var moved=hand.copyWithCount(1);
  p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);locker.setItem(vacant,moved);locker.setChanged();p.getInventory().setChanged();
  p.swing(InteractionHand.OFF_HAND,true);
  l.playSound(null,locker.getBlockPos(),net.minecraft.sounds.SoundEvents.BARREL_OPEN,net.minecraft.sounds.SoundSource.BLOCKS,.65f,1f);
  d.files.put(f.id,f.close(p.getUUID(),locker.getBlockPos()));d.setDirty();
  say(p,"案号 "+shortId(f.id)+" 已结案：尸检、证词和实物已归档。");
  System.out.println("GODONE_DETECTIVE_CLOSED case="+shortId(f.id)+" locker="+locker.getBlockPos());
 }
 private static void report(ServerPlayer p,File f){
  if(f.closed()){say(p,"案号 "+shortId(f.id)+" 已结案。");return;}
  var w=note(data(p.serverLevel()),p,f);
  say(p,"案号 "+shortId(f.id)+" · 尸检 "+flag(w.body)+" · 证词 "+flag(w.testimony)+" · 实物 "+flag(exhibit(p,f)>=0)+
    " · 嫌疑人 "+flag(w.selected!=null)+"；蹲下右键警局证物桶提交。");
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void protectLocker(BlockEvent.BreakEvent e){
  if(e.getLevel() instanceof ServerLevel l&&works(l)&&data(l).files.values().stream().anyMatch(f->e.getPos().equals(f.custody))){
   e.setCanceled(true);if(e.getPlayer() instanceof ServerPlayer p)say(p,"这里存有已归档的案卷证物。");
  }
 }
 private static String shortId(UUID id){return id.toString().substring(0,8);}
 private static String flag(boolean b){return b?"✓":"待查";}
 private static void say(ServerPlayer p,String t){p.displayClientMessage(Component.literal(t),true);}
 private static void accept(PlayerInteractEvent.RightClickBlock e){e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);}
 private static final class Data extends SavedData {
  static final Factory<Data> FACTORY=new Factory<>(Data::new,Data::load,null);
  final LinkedHashMap<UUID,File> files=new LinkedHashMap<>();final Map<UUID,Work> work=new HashMap<>();final Map<UUID,Allegation> allegations=new HashMap<>();
  static UUID id(CompoundTag t,String k){return t.hasUUID(k)?t.getUUID(k):null;}
  static Data load(CompoundTag n,HolderLookup.Provider provider){
   var d=new Data();
   for(var q:n.getList("Files",Tag.TAG_COMPOUND)){
    var t=(CompoundTag)q;var ref=id(t,"Id");var body=id(t,"Body");var suspect=id(t,"Suspect");var sample=id(t,"Seal");
    if(ref==null||body==null||suspect==null||sample==null||t.getString("Town").isBlank()||d.files.size()>=CASES_LIMIT)continue;
    d.files.put(ref,new File(ref,body,t.getString("Victim"),t.getString("Town"),BlockPos.of(t.getLong("Scene")),t.getLong("At"),
      suspect,t.getString("SuspectName"),id(t,"Witness"),t.getString("WitnessName"),sample,id(t,"Assembly"),id(t,"ClosedBy"),t.contains("Vault")?BlockPos.of(t.getLong("Vault")):null));
   }
   for(var q:n.getList("Work",Tag.TAG_COMPOUND)){
    var t=(CompoundTag)q;var owner=id(t,"Player");var f=id(t,"Id");if(owner==null||!d.files.containsKey(f))continue;
    d.work.put(owner,new Work(owner,f,t.getBoolean("Body"),t.getBoolean("Statement"),id(t,"Selected")));
   }
   for(var q:n.getList("Allegations",Tag.TAG_COMPOUND)){
    var t=(CompoundTag)q;var f=id(t,"Case");var person=id(t,"Accused");
    if(f!=null&&person!=null&&d.files.containsKey(f))d.allegations.put(f,new Allegation(person,t.getString("Name")));
   }
   return d;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider provider){
   var list=new ListTag();for(var f:files.values()){
    var t=new CompoundTag();t.putUUID("Id",f.id);t.putUUID("Body",f.body);t.putString("Victim",f.victim);t.putString("Town",f.town);
    t.putLong("Scene",f.scene.asLong());t.putLong("At",f.at);t.putUUID("Suspect",f.suspect);t.putString("SuspectName",f.suspectName);
    if(f.witness!=null)t.putUUID("Witness",f.witness);t.putString("WitnessName",f.witnessName);t.putUUID("Seal",f.sample);if(f.assembly!=null)t.putUUID("Assembly",f.assembly);
    if(f.closed()){t.putUUID("ClosedBy",f.solvedBy);t.putLong("Vault",f.custody.asLong());}list.add(t);
   }
   var notes=new ListTag();for(var w:work.values()){
    var t=new CompoundTag();t.putUUID("Player",w.handler);t.putUUID("Id",w.incident);t.putBoolean("Body",w.body);
    t.putBoolean("Statement",w.testimony);if(w.selected!=null)t.putUUID("Selected",w.selected);notes.add(t);
   }
   var allegationsTag=new ListTag();
   allegations.forEach((key,a)->{var t=new CompoundTag();t.putUUID("Case",key);t.putUUID("Accused",a.accused);t.putString("Name",a.name);allegationsTag.add(t);});
   n.put("Files",list);n.put("Work",notes);n.put("Allegations",allegationsTag);return n;
  }
 }
}

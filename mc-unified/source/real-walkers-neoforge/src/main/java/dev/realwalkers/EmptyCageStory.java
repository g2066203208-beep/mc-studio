package dev.realwalkers;

import java.util.*;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.particles.ParticleTypes;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static net.minecraft.commands.Commands.*;
import static dev.realwalkers.EmptyCagePlot.*;

@EventBusSubscriber(modid="realwalkers")
public final class EmptyCageStory extends SavedData {
 private enum Site{
  STATION("create:track_station"), CAGE("minecraft:barrel"), MANIFEST("minecraft:lectern"),
  BANK("minecraft:lectern"), ECHO("minecraft:amethyst_block"), BOARD("minecraft:lectern");
  final String block;Site(String id){block=id;}
  boolean matches(BlockState s){return BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString().equals(block);}
 }
 private enum Actor{
  WITNESS("温棠","机械城检票员","我没看清来了几个人。列车到站前，银角鹿的影子已经从空笼里走了出来。"),
  GAO("岑砺","断角会领头人","他见过银角鹿栖息地被拍卖，后来却把自己变成了另一位卖家。"),
  HE("荷锈","断角会驯养人","她要带走的是活物，不是钱。鹿的脚环上还有她刻下的放生地名字。"),
  HU("乌汀","断角会契约师","空笼里的回声和银行账页上的回声，是同一道契约。");
  final String name,role,line;Actor(String n,String r,String l){name=n;role=r;line=l;}
 }
 private final EnumMap<Site,BlockPos> sites=new EnumMap<>(Site.class);
 private final EnumMap<Actor,UUID> actors=new EnumMap<>(Actor.class);
 private final Map<UUID,Integer> files=new HashMap<>();
 private final LinkedHashMap<String,String> photos=new LinkedHashMap<>();
 private int stage;private long since;private UUID train;
 private static final Factory<EmptyCageStory> FACTORY=new Factory<>(EmptyCageStory::new,EmptyCageStory::load,null);
 private static EmptyCageStory at(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,"godone_empty_cage");}
 private static EmptyCageStory load(CompoundTag t,HolderLookup.Provider regs){
  var s=new EmptyCageStory();var po=t.getCompound("Sites");var ap=t.getCompound("Cast");
  for(Site q:Site.values())if(po.contains(q.name()))s.sites.put(q,BlockPos.of(po.getLong(q.name())));
  for(Actor q:Actor.values())if(ap.hasUUID(q.name()))s.actors.put(q,ap.getUUID(q.name()));
  for(var row:t.getList("WitnessFrames",Tag.TAG_COMPOUND)){
   var n=(CompoundTag)row;String id=n.getString("Id"),v=n.getString("View");
   if(s.photos.size()<18&&photoId(id)&&Set.of("BACK","SIDE","OBSCURED").contains(v))s.photos.put(id,v);
  }
  var proof=t.getCompound("Evidence");
  for(String k:proof.getAllKeys())try{s.files.put(UUID.fromString(k),proof.getInt(k)&63);}catch(IllegalArgumentException ignored){}
  s.stage=Math.clamp(t.getInt("Stage"),0,2);s.since=t.getLong("Since");if(t.hasUUID("Train"))s.train=t.getUUID("Train");return s;
 }
 @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider regs){
  var po=new CompoundTag();sites.forEach((k,v)->po.putLong(k.name(),v.asLong()));t.put("Sites",po);
  var ap=new CompoundTag();actors.forEach((k,v)->ap.putUUID(k.name(),v));t.put("Cast",ap);
  var frames=new ListTag();photos.forEach((raw,view)->{var n=new CompoundTag();n.putString("Id",raw);n.putString("View",view);frames.add(n);});t.put("WitnessFrames",frames);
  var ev=new CompoundTag();files.forEach((k,v)->ev.putInt(k.toString(),v));t.put("Evidence",ev);
  t.putInt("Stage",stage);t.putLong("Since",since);if(train!=null)t.putUUID("Train",train);return t;
 }
 private static void msg(ServerPlayer p,String s){p.sendSystemMessage(Component.literal(s));}
 private static boolean primary(ServerLevel l){return l.dimension()==net.minecraft.world.level.Level.OVERWORLD;}
 private static boolean play(ServerPlayer p){return p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL;}
 private static boolean photoId(String id){return id.matches("[A-Za-z0-9_.-]{1,128}");}
 static boolean storySuspect(ServerLevel l,UUID id){
  var cast=at(l.getServer().overworld()).actors;
  return cast.entrySet().stream().anyMatch(e->e.getKey()!=Actor.WITNESS&&e.getValue().equals(id));
 }
 private static boolean clearRay(ServerPlayer p,LivingEntity target,Vec3 point){
  Vec3 eye=p.getEyePosition();
  var l=p.serverLevel();var hit=l.clip(new ClipContext(eye,point,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
  if(hit.getType()!=HitResult.Type.MISS)return false;
  return l.getEntitiesOfClass(LivingEntity.class,new AABB(eye,point).inflate(.1),
     e->e!=p&&e!=target&&e.isAlive()&&!e.isInvisible()&&!e.isSpectator()).stream()
     .noneMatch(e->e.getBoundingBox().clip(eye,point).isPresent());
 }
 /** The server receives the real Exposure shutter and never creates or poses its subjects. */
 static boolean witnessFrame(ServerPlayer camera,List<?> inFrame,String original){
  if(!primary(camera.serverLevel()))return false;
  var d=at(camera.serverLevel());
  var suspects=inFrame.stream().filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
    .filter(w->storySuspect(camera.serverLevel(),w.getUUID())).distinct().toList();
  if(suspects.isEmpty())return false;
  if(d.stage==0||!photoId(original))return true;
  String result="";
  for(var w:suspects){
   if(!w.isAlive()||w.isInvisible())return true;
   Vec3 eye=w.getEyePosition(),delta=camera.getEyePosition().subtract(eye);
   double length=delta.length();if(length<14||length>42)return true; // a nearby accomplice invalidates the whole frame
   Vec3 forward=Vec3.directionFromRotation(0,w.getYHeadRot()), flat=new Vec3(delta.x,0,delta.z).normalize();
   double dot=forward.dot(flat);Vec3 across=new Vec3(forward.z,0,-forward.x).scale(w.getBbWidth()*.20);
   boolean head=clearRay(camera,w,eye)||clearRay(camera,w,eye.add(across))||clearRay(camera,w,eye.subtract(across));
   boolean body=clearRay(camera,w,w.position().add(0,w.getBbHeight()*.55,0));
   String kind=distantView(length,dot,head,body);
   if(kind.isEmpty())return true; // no frontal image or wholly obscured actor can become a wanted attachment
   if(result.isEmpty())result=kind;
  }
  if(d.photos.containsKey(original))return true;
  String type=result;var same=d.photos.entrySet().stream().filter(e->e.getValue().equals(type)).toList();
  if(same.size()>=6)d.photos.remove(same.getFirst().getKey());
  d.photos.put(original,type);d.setDirty();return true;
 }
 private void issuePhoto(ServerPlayer p){
  if(stage!=2||photos.isEmpty()){msg(p,"悬赏栏没有合格的远景照片，未消耗地图。");return;}
  var frame=new ArrayList<>(photos.entrySet()).get(p.serverLevel().getRandom().nextInt(photos.size()));
  var data=new CompoundTag();data.putBoolean("Anonymous",true);data.putString("Organization","断角会");
  data.putString("Name","？（不明）");data.putString("RawExposure",frame.getKey());data.putString("FaceView",frame.getValue());
  var notice=new ItemStack(WantedNotice.NOTICE);notice.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
  notice.set(DataComponents.CUSTOM_NAME,Component.literal("断角会悬赏令 · 远景目击照"));
  var resource=p.getMainHandItem();
  if(resource.getCount()==1)p.setItemInHand(InteractionHand.MAIN_HAND,notice);
  else if(p.getInventory().add(notice))resource.shrink(1);
  else{msg(p,"背包没有空位，未消耗地图。");return;}
  p.inventoryMenu.broadcastChanges();msg(p,"已领取可张贴的远景悬赏照，人物身份仍不明。");
 }
 private static void used(PlayerInteractEvent.RightClickBlock e){e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);e.getEntity().swing(e.getHand(),true);}
 private static void used(PlayerInteractEvent.EntityInteract e){e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);e.getEntity().swing(e.getHand(),true);}
 private static void points(ServerLevel l,BlockPos p,int tone){
  l.sendParticles(tone==0?ParticleTypes.SOUL:ParticleTypes.ENCHANT,p.getX()+.5,p.getY()+1.1,p.getZ()+.5,15,.28,.36,.28,.03);
  l.playSound(null,p,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,.7f,tone==0?.72f:1.15f);
 }
 private static UUID presentTrain(ServerLevel l,BlockPos pos){
  if(!l.hasChunkAt(pos))return null;var be=l.getBlockEntity(pos);
  if(be==null||!be.getClass().getName().equals("com.simibubi.create.content.trains.station.StationBlockEntity"))return null;
  try{
   var st=be.getClass().getMethod("getStation").invoke(be);if(st==null)return null;
   var tr=st.getClass().getMethod("getPresentTrain").invoke(st);if(tr==null)return null;
   Object value=tr.getClass().getField("id").get(tr);return value instanceof UUID id?id:null;
  }catch(ReflectiveOperationException|LinkageError ignored){return null;}
 }
 private boolean ready(ServerLevel l){
  for(Site site:Site.values()){
   var pos=sites.get(site);if(pos==null)return false;
   if(l.hasChunkAt(pos)&&!site.matches(l.getBlockState(pos)))return false;
  }
  if(!actors.containsKey(Actor.WITNESS))return false;
  var station=sites.get(Site.STATION);
  return station.distSqr(sites.get(Site.CAGE))<=400&&station.distSqr(sites.get(Site.MANIFEST))<=576;
 }
 private void begin(ServerLevel l,ServerPlayer p,BlockPos at){
  if(stage!=0){msg(p,stage==1?"列车上的银角鹿印正发光。":"列车事件已发生。到站台检查空笼和货运簿。");return;}
  if(!ready(l)){msg(p,"主线未部署：车站、空笼、货运簿、银行账簿、回声石、结案台和检票员必须就位。");return;}
  var id=presentTrain(l,at);
  if(id==null){msg(p,"等机械动力的实际列车停靠本站。矿车不会启动这一章。");return;}
  train=id;since=l.getGameTime();stage=1;setDirty();points(l,at,0);
  msg(p,"《空笼列车》：车站钟停了一拍。几道辨不清的影子从银角封印里闪过。");
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  if(e.getServer().getTickCount()%10!=0)return;
  var l=e.getServer().overworld();var d=at(l);if(d.stage!=1||l.getGameTime()-d.since<75)return;
  var station=d.sites.get(Site.STATION);if(station==null||!l.hasChunkAt(station))return;
  var cage=d.sites.get(Site.CAGE);if(cage==null||!Site.CAGE.matches(l.getBlockState(cage)))return;
  d.stage=2;d.setDirty();points(l,cage,0);
  for(var entry:d.actors.entrySet())if(entry.getKey()!=Actor.WITNESS&&l.getEntity(entry.getValue()) instanceof Walker npc&&npc.distanceToSqr(Vec3.atCenterOf(cage))<20*20)
   NpcPerformanceRuntime.play(npc,NpcPerformance.Action.SCAN,NpcPerformance.Mood.STERN,5);
  for(var p:l.players())if(p.distanceToSqr(Vec3.atCenterOf(station))<28*28)msg(p,"钟声恢复。银角鹿不见了，空笼里只剩模糊的符印。");
 }
 private void add(ServerPlayer p,int bit,String line){
  int was=files.getOrDefault(p.getUUID(),0), now=record(was,bit);
  if(now!=was){files.put(p.getUUID(),now);setDirty();}
  msg(p,line);
  if(!readyForBank(was)&&readyForBank(now))msg(p,"三份线索互证：断角会的组织记号与符印相同，但无法指认个人。去机械城银行，查银角鹿被写进了哪张契约。");
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void click(PlayerInteractEvent.RightClickBlock e){
  if(!(e.getEntity() instanceof ServerPlayer p)||!(e.getLevel() instanceof ServerLevel l)||!primary(l)||!play(p)||
   e.getHand()!=InteractionHand.MAIN_HAND||!p.isShiftKeyDown())return;
  var d=at(l);var q=e.getPos();
  var site=d.sites.entrySet().stream().filter(v->v.getValue().equals(q)&&v.getKey().matches(l.getBlockState(q))).map(Map.Entry::getKey).findFirst().orElse(null);
  if(site==null)return;
  if(site==Site.BOARD&&p.getMainHandItem().is(Items.MAP)){used(e);d.issuePhoto(p);return;}
  if(site==Site.BOARD&&p.getMainHandItem().is(Items.PAPER)){
   used(e);
   if(d.stage!=2){msg(p,"悬赏簿尚未刊出。");return;}
   var proof=d.files.getOrDefault(p.getUUID(),0);
   ItemStack notice=new ItemStack(Items.WRITTEN_BOOK);
   notice.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(Filterable.passThrough("断角会悬赏令"),"机械城告示署",0,
      EmptyCagePlot.publicNotice((proof&BANK_LEDGER)!=0).stream().map(x->Filterable.<Component>passThrough(Component.literal(x))).toList(),true));
   var paper=p.getMainHandItem();
   if(paper.getCount()==1)p.setItemInHand(InteractionHand.MAIN_HAND,notice);
   else if(p.getInventory().add(notice))paper.shrink(1);
   else{msg(p,"背包没有空位，未消耗纸张。");return;}
   p.inventoryMenu.broadcastChanges();msg(p,"已领到断角会悬赏令。");return;
  }
  if(!p.getMainHandItem().isEmpty())return;
  used(e);
  if(site==Site.STATION){d.begin(l,p,q);return;}
  if(d.stage!=2){msg(p,"这一处还没有案情。");return;}
  int proof=d.files.getOrDefault(p.getUUID(),0);
  if((site==Site.BANK||site==Site.ECHO||site==Site.BOARD)&&!readyForBank(proof)){msg(p,"先核对列车上的符印、货运簿和检票员证词。");return;}
  switch(site){
   case CAGE->{points(l,q,0);d.add(p,SEAL,"空笼的银角封印：几道刻痕的落款全都磨掉了。被带走的不是现款。");}
   case MANIFEST->d.add(p,EmptyCagePlot.MANIFEST,"货运簿：车上交接的是活着的银角鹿。付款栏盖的是银行的兽契印。");
   case BANK->d.add(p,BANK_LEDGER,"《空白金库》：账簿显示银角鹿的契约被转卖。银行所谓失窃的，是一页会记得签名的魔法账纸。");
   case ECHO->{points(l,q,1);d.add(p,BANK_ECHO,"回声石重现了两份契约：兽契转卖不是检票员做的；银行出具的收据和一份无名副本对不上。");}
   case BOARD->{if(record(proof,CLOSED)==proof&&(proof&CLOSED)==0){msg(p,"结案前还要亲自对照银行账簿和回声石。");return;}
    d.add(p,CLOSED,"结案：确认此案与断角会有关，个人身份仍不明；另立案调查银行转卖兽契。温棠不因这一案被列为嫌疑人。");}
   default->{}
  }
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void witness(PlayerInteractEvent.EntityInteract e){
  if(!(e.getEntity() instanceof ServerPlayer p)||!(e.getLevel() instanceof ServerLevel l)||!primary(l)||!play(p)||
    e.getHand()!=InteractionHand.MAIN_HAND||!p.isShiftKeyDown()||!p.getMainHandItem().isEmpty())return;
  var d=at(l);if(d.stage!=2||d.actors.isEmpty()||!p.hasLineOfSight(e.getTarget())||p.distanceToSqr(e.getTarget())>16)return;
  for(var pair:d.actors.entrySet())if(pair.getKey()==Actor.WITNESS&&pair.getValue().equals(e.getTarget().getUUID())){
   var a=pair.getKey();used(e);
   if(e.getTarget() instanceof Walker npc)NpcPerformanceRuntime.play(npc,NpcPerformance.Action.EXPLAIN,NpcPerformance.Mood.CONCERNED,3);
   d.add(p,TESTIMONY,a.name+"（"+a.role+"）："+a.line);
   return;
  }
 }
 private static int bindSite(ServerPlayer p,String name){
  if(!primary(p.serverLevel()))return 0;var l=p.serverLevel();var d=at(l);
  if(d.stage!=0){msg(p,"已经开案，不能移动证据场所。");return 0;}
  final Site kind;try{kind=Site.valueOf(name.toUpperCase(Locale.ROOT));}catch(IllegalArgumentException x){msg(p,"未知场所。");return 0;}
  var eyes=p.getEyePosition();var hit=l.clip(new ClipContext(eyes,eyes.add(p.getViewVector(1).scale(5)),ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
  if(hit.getType()!=HitResult.Type.BLOCK||!kind.matches(l.getBlockState(hit.getBlockPos()))){msg(p,"请看向五格内的 "+kind.block);return 0;}
  var q=hit.getBlockPos();if(d.sites.entrySet().stream().anyMatch(v->v.getKey()!=kind&&q.equals(v.getValue()))){msg(p,"不同证据不能复用同一个方块。");return 0;}
  d.sites.put(kind,q.immutable());d.setDirty();msg(p,"主线场所已登记 "+kind+" "+q.toShortString());return 1;
 }
 private static int bindActor(ServerPlayer p,String name,Entity entity){
  if(!primary(p.serverLevel())||!(entity instanceof Walker)||p.distanceToSqr(entity)>64)return 0;
  final Actor a;try{a=Actor.valueOf(name.toUpperCase(Locale.ROOT));}catch(IllegalArgumentException x){return 0;}
  var d=at(p.serverLevel());
  if(d.stage!=0||d.actors.entrySet().stream().anyMatch(v->v.getKey()!=a&&v.getValue().equals(entity.getUUID())))return 0;
  d.actors.put(a,entity.getUUID());d.setDirty();msg(p,a.name+"（"+a.role+"）已选角。");return 1;
 }
 @SubscribeEvent public static void command(RegisterCommandsEvent e){
  e.getDispatcher().register(literal("godonestory")
   .then(literal("status").requires(s->s.getEntity() instanceof ServerPlayer).executes(c->{
    var p=c.getSource().getPlayerOrException();var d=at(p.server.overworld());
    int proof=d.files.getOrDefault(p.getUUID(),0);msg(p,"《空笼列车》已核实 "+Integer.bitCount(proof&TRAIN)+"/3；《空白金库》 "+Integer.bitCount(proof&(BANK_LEDGER|BANK_ECHO))+"/2。"+
     ((proof&CLOSED)!=0?" 已结案。":""));return 1;
   }))
   .then(literal("site").requires(s->s.hasPermission(2)).then(argument("site",StringArgumentType.word())
    .suggests((c,b)->net.minecraft.commands.SharedSuggestionProvider.suggest(Arrays.stream(Site.values()).map(v->v.name().toLowerCase(Locale.ROOT)),b))
    .executes(c->bindSite(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"site")))))
   .then(literal("cast").requires(s->s.hasPermission(2)).then(argument("role",StringArgumentType.word())
    .suggests((c,b)->net.minecraft.commands.SharedSuggestionProvider.suggest(Arrays.stream(Actor.values()).map(v->v.name().toLowerCase(Locale.ROOT)),b))
    .then(argument("npc",EntityArgument.entity()).executes(c->bindActor(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"role"),EntityArgument.getEntity(c,"npc")))))));
 }
}

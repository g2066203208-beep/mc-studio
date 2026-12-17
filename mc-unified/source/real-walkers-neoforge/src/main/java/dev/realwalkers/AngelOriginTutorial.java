package dev.realwalkers;

import angelgate.Gate;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Origin-specific lesson. Real resident avatars, native route and consent-based shared hand pose. */
@EventBusSubscriber(modid="realwalkers")
public final class AngelOriginTutorial {
 static final String KEY="GodoneAngelTutorial",ROLE="GodoneAngelLessonRole";
 static final int FRIEND=1,ARCHANGEL=2,WAIT=0,WALK=1,LISTEN=2,ACK=3,DONE=4;
 private static final String[] SPEECH={
  "新来的，先抬头看看云殿的开口。这里的天光一直像傍晚，但钟和大家的作息不会停。",
  "城外有一座被黑潮夺走的城。别急着独自出发，先知道谁能与你同行，遇到夜色就找有守护的地方。",
  "第一次请人同行，不是命令。问清对方愿不愿意；以后登记小队，是你们自己约定的事。",
  "今天到这里。来跟我打声招呼，出天界的门就为你打开。"};
 private static final Map<UUID,Long> BELL_TIMERS=new HashMap<>();
 private static final Map<UUID,Long> NEXT_NAV=new HashMap<>();
 private AngelOriginTutorial(){}
 static boolean angel(GodoneOrigin.Choice c){return c.kind()==GodoneOrigin.Kind.EXISTING&&c.god().equals("angel");}
 private static CompoundTag root(ServerPlayer p){return p.getPersistentData().getCompound("PlayerPersisted");}
 static CompoundTag get(ServerPlayer p){return root(p).getCompound(KEY);}
 private static boolean enrolled(ServerPlayer p){return root(p).contains(KEY,Tag.TAG_COMPOUND);}
 private static void put(ServerPlayer p,CompoundTag n){var save=root(p);save.put(KEY,n);save.putString("RealWalkersStartFaction","angel");p.getPersistentData().put("PlayerPersisted",save);}
 static boolean done(ServerPlayer p){return enrolled(p)&&get(p).getInt("Step")==DONE;}
 static boolean locked(ServerPlayer p){return enrolled(p)&&!p.isCreative()&&!p.isSpectator()&&!done(p);}
 public static boolean ownsGuide(Walker w){return w.getPersistentData().getInt(ROLE)!=0;}
 private static boolean safe(ServerLevel l,BlockPos p){return DivineMeeting.standing(l,p);}
 private static BlockPos nearest(ServerLevel l,BlockPos p,int radius){
  l.getChunkAt(p);
  for(int r=0;r<=radius;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
   if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
   for(int y:new int[]{0,1,2,3,4,5,6,7,8,-1,-2}){
    var q=p.offset(dx,y,dz);if(safe(l,q))return q;
   }
  }return null;
 }
 static BlockPos arrival(ServerLevel heaven){
  var m=DivineMeeting.get(heaven.getServer());var h=m.hall==null?DivineMeeting.anchor(heaven,0):m.hall;
  // A real outer balcony/cloud landing, just beyond the actual council hall's footprint.
  return nearest(heaven,h.offset(31,1,61),9);
 }
 static void markNew(ServerPlayer p,BlockPos arrival){
  if(enrolled(p))return;var n=new CompoundTag();n.putInt("Step",WAIT);n.putLong("Birth",arrival.asLong());
  put(p,n);
  var scoreboard=p.getScoreboard();
  var angels=scoreboard.getPlayerTeam("angel");
  if(angels==null)angels=scoreboard.addPlayerTeam("angel");
  scoreboard.addPlayerToTeam(p.getScoreboardName(),angels);
 }
 static void arriveLate(ServerPlayer p,ServerLevel heaven,BlockPos at){
  markNew(p,at);
  p.setRespawnPosition(heaven.dimension(),at,180,true,false);
  p.changeDimension(new DimensionTransition(heaven,Vec3.atBottomCenterOf(at),Vec3.ZERO,180,0,DimensionTransition.PLAY_PORTAL_SOUND));
 }
 private static void message(ServerPlayer p,String voice,String text){
  var w=actor(p.serverLevel(),get(p),voice.equals("弥尔")?"Friend":"Speaker");
  OriginSpeech.show(p,w,text,"",0,null);
 }
 private static void handOffer(ServerPlayer p,Walker w){
  if(!OriginSpeech.pending(p,w))OriginSpeech.show(p,w,"大天使马上开会。走近些，把手给我。","牵手",0,v->interactWith(v,w,FRIEND));
 }
 private static void speechPage(ServerPlayer p,Walker w,CompoundTag n){
  if(OriginSpeech.pending(p,w))return;
  int line=n.getInt("Line");if(line>=SPEECH.length){n.putInt("Step",ACK);put(p,n);return;}
  var l=p.serverLevel();w.swing(InteractionHand.MAIN_HAND,true);
  l.playSound(null,w.blockPosition(),SoundEvents.NOTE_BLOCK_CHIME.value(),SoundSource.NEUTRAL,.60f,.86f);
  OriginSpeech.show(p,w,SPEECH[line],line+1==SPEECH.length?"听完了":"继续",0,v->{
   var live=get(v);if(!locked(v)||live.getInt("Step")!=LISTEN||live.getInt("Line")!=line)return;
   live.putInt("Line",line+1);
   if(line+1==SPEECH.length){live.putInt("Step",ACK);put(v,live);interactWith(v,w,ARCHANGEL);}
   else{live.putLong("NextLine",v.getServer().overworld().getGameTime()+7);put(v,live);}
  });
 }
 private static Walker spawn(ServerPlayer p,ServerLevel heaven,CompoundTag n,String key,int role,BlockPos pos){
  if(pos==null)return null;
  Walker w=null;
  if(n.hasUUID(key)){
   var previous=heaven.getEntity(n.getUUID(key));
   if(previous instanceof Walker known&&known.isAlive())return known;
  }
  var type=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("realwalkers","walker"));
  if(!(type.create(heaven) instanceof Walker a))return null;w=a;
  w.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,180,0);
  w.setCustomName(Component.literal(role==FRIEND?"弥尔 · 你的天使朋友":"大天使 · 司会"));
  w.setCustomNameVisible(false);w.setPersistenceRequired();w.setInvulnerable(true);w.ensureCatalogSkin();
  w.assignSocial("angel",role==FRIEND?"heaven_initiate":"archangel");
  w.setAngelRank(role==FRIEND?2:6);
  w.social.temperament=Social.Temperament.FRIENDLY;
  w.getPersistentData().putInt(ROLE,role);w.getPersistentData().putUUID("GodoneAngelPupil",p.getUUID());
  if(role==ARCHANGEL)w.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.GOLDEN_HELMET));
  if(!heaven.addFreshEntity(w))return null;n.putUUID(key,w.getUUID());put(p,n);return w;
 }
 private static Walker actor(ServerLevel l,CompoundTag n,String key){
  return n.hasUUID(key)&&l.getEntity(n.getUUID(key)) instanceof Walker w&&w.isAlive()?w:null;
 }
 private static BlockPos inside(ServerLevel l,BlockPos h){
  return nearest(l,h.offset(8,1,11),5);
 }
 private static void lead(ServerPlayer p,Walker w,BlockPos goal,long now){
  if(goal==null)return;
  if(goal.closerToCenterThan(w.position(),1.3)){w.getNavigation().stop();return;}
  if(w.distanceToSqr(p)>3.3){w.getNavigation().stop();w.getLookControl().setLookAt(p,45,35);return;}
  if(now<NEXT_NAV.getOrDefault(w.getUUID(),0L))return;
  NEXT_NAV.put(w.getUUID(),now+22);
  var nav=w.getNavigation();if(nav instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation g){g.setCanOpenDoors(true);g.setCanPassDoors(true);}
  // Approach the free side aisle at an intermediate waypoint before targeting the chamber.
  var h=DivineMeeting.get(lvl(w).getServer()).hall;
  var middle=h==null?goal:nearest(lvl(w),h.offset(30,1,25),2);
  var step=middle!=null&&w.getZ()>middle.getZ()+2?middle:goal;
  var path=nav.createPath(step,1);
  if(path!=null&&path.canReach())nav.moveTo(path,.72);
  else{
   var f=w.position();var delta=Vec3.atBottomCenterOf(step).subtract(f);
   if(delta.lengthSqr()>1){
    var trial=BlockPos.containing(f.add(delta.normalize().scale(Math.min(7,delta.length()))));
    var shortHop=nearest(lvl(w),trial,2);
    if(shortHop!=null){var next=nav.createPath(shortHop,1);if(next!=null&&next.canReach())nav.moveTo(next,.69);}
   }
  }
 }
 private static ServerLevel lvl(Walker w){return (ServerLevel)w.level();}
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  var s=e.getServer();if(s.getTickCount()%5!=0)return;var l=s.getLevel(Gate.HEAVEN);if(l==null)return;
  for(var p:l.players()){
   if(!locked(p)||!p.isAlive())continue;var n=get(p);var clock=s.overworld().getGameTime();
   var meeting=DivineMeeting.get(s);
   if(meeting.hall==null||meeting.layoutVersion<4){
    meeting.prepare(l,clock);if(meeting.hall==null||meeting.layoutVersion<4)continue;
   }
   var h=meeting.hall;var finish=inside(l,h);if(finish==null)continue;
   int stage=n.getInt("Step");
   var birth=BlockPos.of(n.getLong("Birth"));var friend=actor(l,n,"Friend");
   if(friend==null){
    var pos=nearest(l,stage>=LISTEN?finish.west(2):birth.east(1),4);
    friend=spawn(p,l,n,"Friend",FRIEND,pos);

   }
   if(friend==null)continue;
   if(stage==WAIT){friend.getNavigation().stop();friend.getLookControl().setLookAt(p,40,25);handOffer(p,friend);continue;}
   if(stage==WALK){
    if(!Handholding.guided(friend,p)){friend.getNavigation().stop();n.putInt("Step",WAIT);put(p,n);handOffer(p,friend);continue;}
    if(finish.closerToCenterThan(p.position(),3.1)&&finish.closerToCenterThan(friend.position(),3.0)){
     Handholding.releaseGuided(friend,p);friend.getNavigation().stop();n.putInt("Step",LISTEN);n.putInt("Line",0);n.putLong("NextLine",clock+15);put(p,n);
    }else lead(p,friend,finish,clock);
    continue;
   }
   var arch=actor(l,n,"Speaker");
   if(arch==null)arch=spawn(p,l,n,"Speaker",ARCHANGEL,nearest(l,h.offset(1,1,8),4));
   if(arch==null||stage!=LISTEN||!p.hasLineOfSight(arch)||!p.closerThan(arch,12)||clock<n.getLong("NextLine"))continue;
   arch.getLookControl().setLookAt(p,35,20);
   speechPage(p,arch,n);
  }
 }
 @SubscribeEvent(priority=EventPriority.HIGHEST)
 public static void interact(PlayerInteractEvent.EntityInteract event){
  if(event.getHand()!=InteractionHand.MAIN_HAND||!(event.getEntity() instanceof ServerPlayer p)||!(event.getTarget() instanceof Walker w)||
    p.serverLevel().dimension()!=Gate.HEAVEN||!locked(p)||!p.hasLineOfSight(w)||!p.closerThan(w,4))return;
  var tags=w.getPersistentData();if(!tags.hasUUID("GodoneAngelPupil")||!tags.getUUID("GodoneAngelPupil").equals(p.getUUID()))return;
  if(!OriginSpeech.pending(p,w)&&tags.getInt(ROLE)==FRIEND)handOffer(p,w);
  event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);
 }
 private static void interactWith(ServerPlayer p,Walker w,int type){
  if(!locked(p)||p.serverLevel()!=w.level()||!w.isAlive()||!p.hasLineOfSight(w))return;
  var n=get(p);
  if(type==FRIEND&&n.getInt("Step")==WAIT){
   w.getLookControl().setLookAt(p,45,35);
   if(!Handholding.startGuided(w,p)){handOffer(p,w);return;}
   w.swing(InteractionHand.MAIN_HAND,true);n.putInt("Step",WALK);put(p,n);
   message(p,"弥尔","手给我。朝议事厅走，你随时可以停下。");return;
  }
  if(type==ARCHANGEL&&n.getInt("Step")==ACK){
   n.putInt("Step",DONE);put(p,n);w.swing(InteractionHand.MAIN_HAND,true);
   message(p,"大天使","天界第一课完成。现在可以走出天界，去做你的第一个选择了。");return;
  }
  if(type==ARCHANGEL)message(p,"大天使","先把会听完。");
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void travel(EntityTravelToDimensionEvent e){
  if(e.getEntity() instanceof ServerPlayer p&&p.serverLevel().dimension()==Gate.HEAVEN&&e.getDimension()!=Gate.HEAVEN&&locked(p)){
   e.setCanceled(true);var now=p.serverLevel().getGameTime();
   if(now>BELL_TIMERS.getOrDefault(p.getUUID(),0L)){BELL_TIMERS.put(p.getUUID(),now+60);message(p,"弥尔","先听完大天使的开场会，天界门才会放行。");}
  }
 }
 @SubscribeEvent public static void confirmTravel(PlayerEvent.PlayerChangedDimensionEvent e){
  if(e.getEntity() instanceof ServerPlayer p&&e.getFrom()==Gate.HEAVEN&&e.getTo()!=Gate.HEAVEN&&locked(p)){
   var l=p.getServer().getLevel(Gate.HEAVEN);
   var at=l==null?null:arrival(l);if(at==null)return;
   message(p,"弥尔","第一课还没结束，我在天界等你。");
   p.getServer().execute(()->{if(locked(p)&&p.serverLevel().dimension()!=Gate.HEAVEN)
    p.changeDimension(new DimensionTransition(l,Vec3.atBottomCenterOf(at),Vec3.ZERO,0,0,DimensionTransition.DO_NOTHING));});
  }
 }
}

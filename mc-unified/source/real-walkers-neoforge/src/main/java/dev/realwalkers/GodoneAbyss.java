package dev.realwalkers;

import dev.realwalkers.territory.TerritoryHundredRuntime;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.*;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.joml.Vector3f;

/** Godone's fictional night realm: city wards, phasing shades, native dimension transfer and tower trials. */
@EventBusSubscriber(modid="realwalkers")
public final class GodoneAbyss {
 static final ResourceKey<Level> REALM=ResourceKey.create(Registries.DIMENSION,id("abyss"));
 private static final ResourceLocation MUD=id("abyss_mud");
 private static Block mud;
 static Block mudBlock(){return mud;}
 static boolean protectedGround(ServerLevel l,BlockPos pos){return inside(l,pos)||RoadPrayerWard.protectsGround(l,pos);}
 static final int FLOOR=64, STEP=10, FLOORS=9, DROP_Y=249, DROP_X=44, RADIUS=55;
 private static final String GUIDE="godone_abyss_citizen",HOSTILE="godone_abyss_echo",WILD="godone_abyss_wild",SHADE="godone_abyss_shade";
 private static final String FALL="GodoneAbyssArrival", GRACE="GodoneAbyssGrace";
 private static final String FIRST_TRACK="GodoneFirstNightExitTracked",FIRST_PENDING="GodoneFirstNightExitPending";
 private static final DustParticleOptions SLUDGE=new DustParticleOptions(new Vector3f(.095f,.047f,.135f),1.38f);
 private static final Map<MinecraftServer,Runtime> LIVE=new WeakHashMap<>();
 private static final ResourceLocation TETHER=id("abyss_tether");
 private static final int CONTEST_TICKS=108,SINK_TICKS=28,ESCAPE_SCORE=3,HUNT_TICKS=280;
 private static final boolean CONTEST_LOG=Boolean.getBoolean("godone.qa.abyssContest");
 private enum HuntStage { PURSUIT, GRAPPLE, SINK }
 private static final class Hunt{
  final UUID person,mob;final long start;
  HuntStage stage=HuntStage.PURSUIT;
  long stageAt,nextHit;
  int score,beat=-1;
  boolean crouched;
  Vec3 side=Vec3.ZERO;
  Hunt(UUID person,UUID mob,long start){this.person=person;this.mob=mob;this.start=start;}
 }
 /** 0..3 physical input windows, one success per window, independent of tick parity. */
 static int contestBeat(long elapsed){
  long phase=elapsed-8;
  return phase>=0&&phase<96&&phase%24<14?(int)(phase/24):-1;
 }
 private static final class Runtime{
  final Map<UUID,Hunt> hunts=new LinkedHashMap<>();final Map<UUID,Long> huntNext=new HashMap<>();

 }
 private record Progress(int points,int floor,int kills,boolean joined){}
 private static ResourceLocation id(String n){return ResourceLocation.fromNamespaceAndPath("realwalkers",n);}
 @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
 public static final class Registration {
  @SubscribeEvent public static void blocks(RegisterEvent e){e.register(Registries.BLOCK,MUD,()->{
   mud=new Block(net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(Blocks.BLACK_CONCRETE).noCollission().noOcclusion().isSuffocating((st,w,pos)->false).strength(-1,3600000));
   return mud;
  });}
 }
 private static final class State extends SavedData{
  static final Factory<State> FACTORY=new Factory<>(State::new,State::load,null);
  int built,citadel;boolean citizens;
  final Map<UUID,Progress> people=new HashMap<>();
  static State load(CompoundTag n,HolderLookup.Provider provider){
   var s=new State();s.built=Math.clamp(n.getInt("Built"),0,GRID*GRID);s.citizens=n.getBoolean("Citizens");s.citadel=Math.clamp(n.getInt("Citadel"),0,AbyssCitadelPlan.cells().size());
   for(var value:n.getList("People",Tag.TAG_COMPOUND)){
    var t=(CompoundTag)value;if(!t.hasUUID("Id")||s.people.size()>=8192)continue;
    s.people.put(t.getUUID("Id"),new Progress(Math.clamp(t.getInt("Points"),0,1000000),Math.clamp(t.getInt("Floor"),0,FLOORS),Math.clamp(t.getInt("Kills"),0,3),t.getBoolean("Joined")));
   }return s;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider provider){
   n.putInt("Built",built);n.putInt("Citadel",citadel);n.putBoolean("Citizens",citizens);var byPlayer=new ListTag();
   people.forEach((u,p)->{var t=new CompoundTag();t.putUUID("Id",u);t.putInt("Points",p.points);t.putInt("Floor",p.floor);t.putInt("Kills",p.kills);t.putBoolean("Joined",p.joined);byPlayer.add(t);});
   n.put("People",byPlayer);return n;
  }
 }
 private static State state(ServerLevel l){return l.getServer().overworld().getDataStorage().computeIfAbsent(State.FACTORY,"godone_abyss");}
 public static boolean citadelReady(ServerLevel l){return l.dimension()==REALM&&state(l).citadel==AbyssCitadelPlan.cells().size();}
 private static Progress progress(State s,UUID u){return s.people.getOrDefault(u,new Progress(0,0,0,false));}
 private static void save(State s,UUID u,Progress p){if(s.people.containsKey(u)||s.people.size()<8192){s.people.put(u,p);s.setDirty();}}
 private static boolean inside(ServerLevel l,BlockPos p){
  if(!WantedWarrants.location(l,p).isBlank())return true;
  int x=p.getX()>>4,z=p.getZ()>>4;
  return TerritoryHundredRuntime.claims(l.getServer()).stream().anyMatch(c->c.owns(x,z));
 }
 private static boolean protectedByWard(ServerLevel l,LivingEntity p){return inside(l,p.blockPosition())||RoadPrayerWard.protects(p);}
 private static boolean prey(ServerLevel l,LivingEntity e){
  return e.isAlive()&&!AbyssMudTransit.active(e)&&!e.isSpectator()&&!coveredVehicle(e)&&!e.isVehicle()&&!e.isSleeping()&&
    (!(e instanceof Walker w)||!w.isLawfullyRestrained())&&(!(e instanceof ServerPlayer p)||!p.isCreative())&&
    e.getPersistentData().getLong(GRACE)<l.getGameTime()&&!protectedByWard(l,e);
 }
 private static boolean coveredVehicle(LivingEntity e){
  var cart=e.getVehicle();
  if(cart==null)return false;
  var key=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(cart.getType());
  return "trotting_wagons:conestoga_wagon".equals(key.toString())&&cart.getControllingPassenger()!=e
       ||cart.getTags().contains("godone_covered_wagon")&&cart.getControllingPassenger()!=e;
 }
 static void firstNightExit(ServerPlayer player){
  var l=player.serverLevel();var data=player.getPersistentData();
  if(!night(l)||data.getBoolean(FIRST_TRACK))return;
  if(coveredVehicle(player)){data.putBoolean(FIRST_TRACK,true);return;}
  data.putLong(FIRST_PENDING,l.getGameTime()+200);
 }
 private static boolean night(ServerLevel l){long phase=Math.floorMod(l.getDayTime(),24000L);return phase>=13200&&phase<=22600;}
 private static void announce(ServerPlayer p,String s){p.displayClientMessage(Component.literal(s),true);}
 private static void dust(ServerLevel l,Vec3 v,int count){l.sendParticles(SLUDGE,v.x,v.y,v.z,count,.33,.52,.33,.022);}
 @SubscribeEvent public static void server(ServerTickEvent.Post event){
  var server=event.getServer();var dark=server.getLevel(REALM);if(dark==null||mud==null)return;
  var over=server.overworld();var rt=LIVE.computeIfAbsent(server,k->new Runtime());var state=state(over);long tick=over.getGameTime();
  if(tick%200==0)rt.huntNext.entrySet().removeIf(e->e.getValue()<tick-200);
  if(state.built<GRID*GRID&&(state.built>0||!dark.players().isEmpty()||night(over)&&over.players().stream().anyMatch(p->prey(over,p)))){
   if(tick%4==0)build(dark,state);
   return; // Don't abduct people into an incomplete landing pad or tower.
  }
  if(state.built<GRID*GRID)return;
  if(tick%2==0&&!dark.players().isEmpty()&&state.citadel<AbyssCitadelPlan.cells().size())buildCitadel(dark,state);
  if(tick%25==0&&!dark.players().isEmpty()){
   if(citadelReady(dark)&&tick%100==0)CitadelBreaker.furnish(dark);
   if(!state.citizens)citizens(dark,state);
   for(var p:dark.players())if(p.getPersistentData().getLong(FALL)<dark.getGameTime()&&!p.isSpectator()&&!p.isCreative())belowTower(dark,state,p);
  }
  if(tick%100==0&&!dark.players().isEmpty()){
   for(var p:dark.players())spawnWild(dark,p);
  }
  if(tick%2==0)advanceHunts(over,dark,rt);
  if(!night(over)||over.players().isEmpty()||tick%40!=0)return;
  for(var player:over.players()){
   if(rt.hunts.size()>=4)break;
   var nearby=over.getEntitiesOfClass(Walker.class,player.getBoundingBox().inflate(24,6,24),w->prey(over,w));
   boolean first=player.getPersistentData().getLong(FIRST_PENDING)>=tick;
   var target=(LivingEntity)(prey(over,player)&&(first||over.random.nextBoolean())?player:nearby.stream().filter(w->!rt.hunts.containsKey(w.getUUID())).findFirst().orElse(null));
   if(target==null&&prey(over,player))target=player;
   if(target==null||rt.hunts.containsKey(target.getUUID())||rt.huntNext.getOrDefault(target.getUUID(),0L)>tick)continue;
   Vec3 point=spawnNear(over,target);
   if(point==null)continue;
   var phantom=AbyssMudShade.create(over);if(phantom==null)continue;
   phantom.addTag(SHADE);
   phantom.moveTo(point.x,point.y,point.z,0,0);
   if(over.addFreshEntity(phantom)){
    rt.huntNext.put(target.getUUID(),tick+20*48);
    var hunt=new Hunt(target.getUUID(),phantom.getUUID(),tick);
    rt.hunts.put(target.getUUID(),hunt);dust(over,point,20);contestLog(hunt,"pursuit",tick);
    if(target instanceof ServerPlayer p){
     if(first){p.getPersistentData().remove(FIRST_PENDING);p.getPersistentData().putBoolean(FIRST_TRACK,true);}
     announce(p,"黑雾逼近！往守护边界跑。");
    }
    over.playSound(null,target.blockPosition(),SoundEvents.SCULK_CLICKING,SoundSource.HOSTILE,.60f,.63f);
   }
  }
 }
 private static Vec3 spawnNear(ServerLevel l,LivingEntity target){
  for(int n=0;n<12;n++){
   double angle=l.random.nextDouble()*Math.PI*2,dist=9+l.random.nextInt(8);
   var v=target.position().add(Math.cos(angle)*dist,.2,Math.sin(angle)*dist);var pos=BlockPos.containing(v);
   if(l.isPositionEntityTicking(pos)&&!inside(l,pos)&&!RoadPrayerWard.protectsGround(l,pos)&&
      l.noCollision(new AABB(v.x-.57,v.y,v.z-.57,v.x+.57,v.y+1.06,v.z+.57)))return v;
  }return null;
 }
 private static void contestLog(Hunt h,String event,long tick){
  if(CONTEST_LOG)System.out.printf(Locale.ROOT,"GODONE_ABYSS_CONTEST event=%s victim=%s shade=%s tick=%d elapsed=%d score=%d%n",
      event,h.person,h.mob,tick,h.stageAt==0?tick-h.start:tick-h.stageAt,h.score);
 }
 private static void tether(LivingEntity e,double amount){
  var move=e.getAttribute(Attributes.MOVEMENT_SPEED);if(move==null)return;
  if(amount==0)move.removeModifier(TETHER);
  else move.addOrUpdateTransientModifier(new AttributeModifier(TETHER,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
 }
 private static void endHunt(ServerLevel over,Hunt h,Entity shade,LivingEntity target,String reason,long now){
  contestLog(h,reason,now);
  if(shade!=null)shade.discard();
  if(target==null)return;
  tether(target,0);
  if(reason.startsWith("escaped")){
   dust(over,target.position(),25);
   if(target instanceof ServerPlayer p)announce(p,reason.equals("escaped_ward")?"守护边界切断了黑泥。":"你挣脱了黑泥！");
   over.playSound(null,target.blockPosition(),SoundEvents.SCULK_CLICKING,SoundSource.HOSTILE,.55f,1.3f);
  }
 }
 private static void grapple(ServerLevel l,Hunt h,Entity shade,LivingEntity target,long now){
  h.stage=HuntStage.GRAPPLE;h.stageAt=now;h.crouched=target.isShiftKeyDown();
  var off=shade.position().subtract(target.position()).multiply(1,0,1);
  h.side=off.lengthSqr()>.025?off.normalize():new Vec3(1,0,0);
  if(shade instanceof AbyssMudShade mudShade){
   mudShade.phase(AbyssMudShade.Phase.GRAPPLE);mudShade.signal(true);
  }
  shade.setCustomName(Component.literal("黑泥之影"));shade.setCustomNameVisible(false);
  tether(target,-.27);
  if(target instanceof ServerPlayer p)announce(p,"黑泥缠上了！亮起时按下蹲键，或打黑影。");
  l.playSound(null,target.blockPosition(),SoundEvents.SCULK_BLOCK_SPREAD,SoundSource.HOSTILE,.95f,.63f);
  contestLog(h,"grapple",now);
 }
 @SubscribeEvent public static void readStruggle(PlayerTickEvent.Post e){
  if(!(e.getEntity() instanceof ServerPlayer p)||p.serverLevel().dimension()!=Level.OVERWORLD)return;
  var l=p.serverLevel();var rt=LIVE.get(l.getServer());
  var h=rt==null?null:rt.hunts.get(p.getUUID());
  if(h==null||h.stage!=HuntStage.GRAPPLE)return;
  boolean down=p.isShiftKeyDown(),pressed=down&&!h.crouched;
  h.crouched=down;
  if(!pressed||protectedByWard(l,p))return;
  long now=l.getGameTime();int beat=contestBeat(now-h.stageAt);
  if(beat<0||h.beat==beat){contestLog(h,"crouch_miss",now);return;}
  h.beat=beat;h.score++;contestLog(h,"crouch_hit",now);
  l.playSound(null,p.blockPosition(),SoundEvents.SCULK_CLICKING,SoundSource.HOSTILE,.55f,1.18f);
  dust(l,p.position().add(0,.28,0),8);
 }
 @SubscribeEvent(priority=EventPriority.LOWEST) public static void strikeShade(AttackEntityEvent e){
  if(!(e.getEntity() instanceof ServerPlayer attacker)||attacker.isSpectator()||attacker.isCreative()||
      attacker.serverLevel().dimension()!=Level.OVERWORLD||!e.getTarget().getTags().contains(SHADE))return;
  var l=attacker.serverLevel();var rt=LIVE.get(l.getServer());if(rt==null)return;
  var shade=e.getTarget();
  for(var h:rt.hunts.values()){
   if(!h.mob.equals(shade.getUUID())||h.stage!=HuntStage.GRAPPLE)continue;
   // Real attack interaction, same server and entity reach, no score from held/spammed input.
   if(!attacker.closerThan(shade,3.4)||!attacker.hasLineOfSight(shade))return;
   long now=l.getGameTime();e.setCanceled(true);
   if(now<h.nextHit||attacker.getAttackStrengthScale(.5f)<.5f)return;
   attacker.resetAttackStrengthTicker();h.nextHit=now+10;h.score+=2;contestLog(h,"shade_hit",now);
   l.playSound(null,shade.blockPosition(),SoundEvents.PLAYER_ATTACK_STRONG,SoundSource.HOSTILE,.64f,.82f);
   dust(l,shade.position(),15);return;
  }
 }
 private static void advanceHunts(ServerLevel over,ServerLevel dark,Runtime rt){
  var it=rt.hunts.entrySet().iterator();long now=over.getGameTime();
  while(it.hasNext()){
   var h=it.next().getValue();var e=over.getEntity(h.person);var shade=over.getEntity(h.mob);
   if(!(e instanceof LivingEntity target)){endHunt(over,h,shade,null,"target_absent",now);it.remove();continue;}
   if(protectedByWard(over,target)){endHunt(over,h,shade,target,"escaped_ward",now);it.remove();continue;}
   if(coveredVehicle(target)){endHunt(over,h,shade,target,"escaped_cover",now);it.remove();continue;}
   if(shade==null||!shade.isAlive()){if(h.stage==HuntStage.PURSUIT)rt.huntNext.put(h.person,now+80);endHunt(over,h,shade,target,h.stage==HuntStage.PURSUIT?"shade_absent":"escaped_shade",now);it.remove();continue;}
   if(now%10==0)AbyssFear.nearby(over,shade);
   if(!night(over)||!prey(over,target)||(h.stage==HuntStage.PURSUIT&&now-h.start>HUNT_TICKS)){
    endHunt(over,h,shade,target,"hunt_ended",now);it.remove();continue;
   }
   if(h.stage==HuntStage.PURSUIT){
    var to=target.position().add(0,.28,0);var step=to.subtract(shade.position());
    var pos=step.lengthSqr()<.17?to:shade.position().add(step.normalize().scale(.51));
    if(!over.hasChunkAt(BlockPos.containing(pos))||inside(over,BlockPos.containing(pos))||RoadPrayerWard.protectsGround(over,BlockPos.containing(pos))){
     endHunt(over,h,shade,target,"hunt_blocked",now);it.remove();continue;
    }
    // The creature phases by its own movement; walls alone are not a ward.
    AbyssMudTransit.traceShade(over,shade,pos);
    if(shade instanceof AbyssMudShade mudShade)mudShade.advanceTo(pos);
    if(now%4==0)dust(over,shade.position(),6);
    if(shade.position().distanceToSqr(to)<=1.40)grapple(over,h,shade,target,now);
    continue;
   }
   long elapsed=now-h.stageAt;
   var v=target.position();
   if(h.stage==HuntStage.GRAPPLE){
    if(h.score>=ESCAPE_SCORE){endHunt(over,h,shade,target,"escaped_struggle",now);it.remove();continue;}
    // A visible shade holds ground at arm's reach; the player's movement remains their own.
    var anchor=v.add(h.side.x*.92,.43,h.side.z*.92);
    var reach=anchor.subtract(shade.position());
    if(reach.lengthSqr()>9){endHunt(over,h,shade,target,"escaped_distance",now);it.remove();continue;}
    var pos=reach.lengthSqr()<.28?anchor:shade.position().add(reach.normalize().scale(.53));
    if(!inside(over,BlockPos.containing(pos))&&!RoadPrayerWard.protectsGround(over,BlockPos.containing(pos))){AbyssMudTransit.traceShade(over,shade,pos);if(shade instanceof AbyssMudShade mudShade)mudShade.advanceTo(pos);}
    int beat=contestBeat(elapsed);boolean ready=beat>=0&&h.beat!=beat;
    if(shade instanceof AbyssMudShade mudShade)mudShade.signal(ready);
    if(now%4==0){
     dust(over,v.add(0,.13,0),ready?19:9);
     if(ready&&target instanceof ServerPlayer p)over.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,shade.getX(),shade.getY()+.21,shade.getZ(),4,.16,.15,.16,.006);
     if(target instanceof ServerPlayer p&&elapsed>=8)
      announce(p,(ready?"§e◆ 现在按下蹲！":"§7◇ 松开，等下一次亮光")+" §f"+h.score+"/"+ESCAPE_SCORE+"　"+Math.max(1,(CONTEST_TICKS-elapsed+19)/20)+"秒");
    }
    if(elapsed>=CONTEST_TICKS){
     h.stage=HuntStage.SINK;h.stageAt=now;tether(target,-.48);if(shade instanceof AbyssMudShade mudShade){mudShade.phase(AbyssMudShade.Phase.SINK);mudShade.signal(false);}
     if(!AbyssHighFall.prepare(dark,mud)){endHunt(over,h,shade,target,"escaped_bad_entry",now);it.remove();continue;}
     if(target instanceof ServerPlayer p)announce(p,"黑泥正在吞没你……");
     over.playSound(null,target.blockPosition(),SoundEvents.SCULK_BLOCK_SPREAD,SoundSource.HOSTILE,1f,.44f);
     contestLog(h,"sink",now);
    }
    continue;
   }
   // Only after losing the input contest does the existing native transfer take control.
   var sink=v.add(h.side.x*.35,-Math.min(.72,elapsed*.028),h.side.z*.35);
   AbyssMudTransit.traceShade(over,shade,sink);if(shade instanceof AbyssMudShade mudShade)mudShade.advanceTo(sink);
   if(now%4==0)dust(over,v.add(0,.09,0),24);
   if(elapsed<SINK_TICKS)continue;
   tether(target,0);contestLog(h,"transfer",now);
   AbyssMudTransit.begin(target);
   shade.discard();it.remove();
  }
 }
 /** Native handoff after a claimed capture; transition staging may invoke this when it has fully sunk. */
 static boolean finishCapture(LivingEntity target){
  if(!(target.level() instanceof ServerLevel home)||home.dimension()!=Level.OVERWORLD||!target.isAlive()||protectedByWard(home,target))return false;
  var dark=home.getServer().getLevel(REALM);if(dark==null)return false;
  var db=state(home);
  if(!AbyssHighFall.prepare(dark,mud))return false;
  var arrival=new Vec3(AbyssHighFall.X+.5,AbyssHighFall.ENTRY_Y-.35,.5);
  var move=target.changeDimension(new DimensionTransition(dark,arrival,new Vec3(0,-.035,0),0,18,DimensionTransition.PLACE_PORTAL_TICKET));
  if(!(move instanceof LivingEntity passenger)||passenger.level()!=dark)return false;
  passenger.getPersistentData().putLong(FALL,dark.getGameTime()+2200);passenger.fallDistance=0;
  passenger.getPersistentData().putLong("GodoneAbyssRoofStart",dark.getGameTime());
  passenger.getPersistentData().putBoolean("GodoneAbyssRoofGravity",passenger.isNoGravity());
  passenger.setNoGravity(true);tether(passenger,-1);
  var uuid=passenger.getUUID();
  if(passenger instanceof ServerPlayer player){
   boolean first=!player.getPersistentData().getBoolean("GodoneAbyssSeenEntry");
   AbyssVeilPacket.send(player,first?AbyssVeilPacket.FIRST:AbyssVeilPacket.RETURN);
   var progress=progress(db,uuid);save(db,uuid,new Progress(progress.points,0,0,true));
  }
  dust(dark,arrival,32);return true;
 }
 @SubscribeEvent public static void arrive(EntityTickEvent.Post event){
  if(!(event.getEntity() instanceof LivingEntity p)||!(p.level() instanceof ServerLevel l)||l.dimension()!=REALM)return;
  var tag=p.getPersistentData();if(!tag.contains(FALL))return;
  if(p.onGround()&&p.getY()<=AbyssHighFall.FLOOR+3&&AbyssHighFall.basin(p.getX(),p.getZ())){
   if(tag.contains("GodoneAbyssRoofStart"))endRoof(p);
   tag.remove(FALL);p.removeEffect(MobEffects.DARKNESS);
   if(p instanceof ServerPlayer player){
    AbyssVeilPacket.send(player,AbyssVeilPacket.LAND);
    announce(player,"你落在了深渊底层。沿魂灯走到石门，可以进黑塔城。这里不用天使币。");
   }
   return;
  }
  if(l.getGameTime()>tag.getLong(FALL)){tag.remove(FALL);if(tag.contains("GodoneAbyssRoofStart"))endRoof(p);return;}
  p.fallDistance=0;
  if(tag.contains("GodoneAbyssRoofStart")){
   if(p.getY()+p.getEyeHeight()<AbyssHighFall.ROOF_BOTTOM-.04){
    endRoof(p);
    if(p instanceof ServerPlayer player){
     boolean first=!tag.getBoolean("GodoneAbyssSeenEntry");
     tag.putBoolean("GodoneAbyssSeenEntry",true);
     AbyssVeilPacket.send(player,first?AbyssVeilPacket.REVEAL:AbyssVeilPacket.FALL_AGAIN);
    }
   }else{
    boolean first=p instanceof ServerPlayer&&!tag.getBoolean("GodoneAbyssSeenEntry");
    int duration=first?AbyssMudTransit.FIRST_ROOF_TICKS:46;
    double elapsed=l.getGameTime()-tag.getLong("GodoneAbyssRoofStart");
    double top=AbyssHighFall.ENTRY_Y-.35;
    double want=top+(AbyssHighFall.ROOF_BOTTOM-.20-p.getEyeHeight()-top)*Math.clamp((elapsed+1)/duration,0,1);
    p.setDeltaMovement(0,Math.clamp(want-p.getY(),-.18,0),0);p.hurtMarked=true;
   }
  }
 }
 private static void endRoof(LivingEntity p){
  var tag=p.getPersistentData();p.setNoGravity(tag.getBoolean("GodoneAbyssRoofGravity"));
  tag.remove("GodoneAbyssRoofGravity");tag.remove("GodoneAbyssRoofStart");tether(p,0);
 }
 @SubscribeEvent public static void landing(LivingFallEvent e){
  if(e.getEntity().level() instanceof ServerLevel l&&l.dimension()==REALM&&e.getEntity().getPersistentData().getLong(FALL)>l.getGameTime())e.setDamageMultiplier(0);
 }
 private static void belowTower(ServerLevel l,State s,ServerPlayer p){
  if(p.getY()<FLOOR-8){
   if(AbyssHighFall.basin(p.getX(),p.getZ())){
    if(p.getY()<AbyssHighFall.FLOOR-7)p.teleportTo(l,AbyssHighFall.X+.5,AbyssHighFall.FLOOR+1.2,.5,90,0);
    return;
   }
   p.teleportTo(l,DROP_X+.5,FLOOR+1.2,.5,90,0);return;
  }
  int level=Math.floorDiv(p.getBlockY()-FLOOR-1,STEP);
  if(level<0||level>=FLOORS||Math.abs(p.getX())>11||Math.abs(p.getZ())>11)return;
  var run=progress(s,p.getUUID());
  if(!run.joined||run.floor!=level)return;
  var area=new AABB(-12,FLOOR+level*STEP+1,-12,12,FLOOR+(level+1)*STEP,12);
  int outstanding=l.getEntitiesOfClass(Monster.class,area,m->m.getTags().contains(HOSTILE)&&m.getPersistentData().hasUUID("Hunter")&&m.getPersistentData().getUUID("Hunter").equals(p.getUUID())).size();
  for(int i=0;i<Math.max(0,3-run.kills-outstanding);i++){
   var mob=EntityType.HUSK.create(l);if(mob==null)break;
   var at=new Vec3(-4+4*i,FLOOR+level*STEP+1.05,3.5);
   if(!l.noCollision(mob,mob.getBoundingBox().move(at.subtract(mob.position()))))continue;
   mob.addTag(HOSTILE);mob.getPersistentData().putUUID("Hunter",p.getUUID());mob.getPersistentData().putInt("AbyssFloor",level);
   mob.setCustomName(Component.literal("暗蚀残影 · "+(level+1)+"层"));mob.moveTo(at.x,at.y,at.z,0,0);
   if(level>=5){mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,20*120,0));}
   if(level>=7){mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,20*120,0));}
   l.addFreshEntity(mob);
  }
 }
 private static void spawnWild(ServerLevel l,ServerPlayer player){
  if(player.isCreative()||player.isSpectator()||!player.onGround()||Math.max(Math.abs(player.getX()),Math.abs(player.getZ()))<57)return;
  if(l.getEntitiesOfClass(Monster.class,player.getBoundingBox().inflate(26,8,26),m->m.getTags().contains(WILD)).size()>=4)return;
  for(int tries=0;tries<8;tries++){
   var pos=player.blockPosition().offset(l.random.nextInt(27)-13,0,l.random.nextInt(27)-13);
   if(!l.hasChunkAt(pos)||pos.distSqr(player.blockPosition())<64||Math.max(Math.abs(pos.getX()),Math.abs(pos.getZ()))<56)continue;
   var at=l.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos);
   var mob=EntityType.HUSK.create(l);if(mob==null)return;
   mob.addTag(WILD);mob.setCustomName(Component.literal("城外暗蚀兽"));
   mob.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
   if(l.noCollision(mob)&&l.addFreshEntity(mob))return;
  }
 }
 @SubscribeEvent(priority=EventPriority.LOWEST) public static void respawn(PlayerRespawnPositionEvent e){
  if(!(e.getEntity() instanceof ServerPlayer p)||p.serverLevel().dimension()!=REALM||p.serverLevel().getLevelData().isHardcore())return;
  var old=e.getDimensionTransition();var l=p.serverLevel();
  if(!progress(state(l),p.getUUID()).joined)return;
  e.setDimensionTransition(new DimensionTransition(l,new Vec3(16.5,FLOOR+1,4.5),Vec3.ZERO,0,0,old.postDimensionTransition()));
 }
 @SubscribeEvent(priority=EventPriority.LOWEST) public static void kills(LivingDeathEvent e){
  var monster=e.getEntity();if(!(monster.level() instanceof ServerLevel l)||l.dimension()!=REALM||(!monster.getTags().contains(HOSTILE)&&!monster.getTags().contains(WILD))||
    !(e.getSource().getEntity() instanceof ServerPlayer player)||player.isCreative()||player.isSpectator())return;
  var tag=monster.getPersistentData();
  if(tag.getBoolean("Credited"))return;
  var s=state(l);var p=progress(s,player.getUUID());if(!p.joined)return;
  if(monster.getTags().contains(WILD)){
   tag.putBoolean("Credited",true);save(s,player.getUUID(),new Progress(Math.min(1000000,p.points+1),p.floor,p.kills,true));announce(player,"猎鬼积分 +1");return;
  }
  if(!tag.hasUUID("Hunter")||!tag.getUUID("Hunter").equals(player.getUUID())||p.floor!=tag.getInt("AbyssFloor")||p.kills>=3)return;
  tag.putBoolean("Credited",true);
  int gain=2+p.floor;
  save(s,player.getUUID(),new Progress(Math.min(1000000,p.points+gain),p.floor,p.kills+1,true));
  announce(player,"猎鬼积分 +"+gain+" · 本层 "+(p.kills+1)+"/3");
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void use(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isCreative()||p.isSpectator()||
      !(e.getLevel() instanceof ServerLevel l)||l.dimension()!=REALM||!e.getPos().closerToCenterThan(p.position(),4.5))return;
  var at=e.getPos();var s=state(l);var v=progress(s,p.getUUID());if(!v.joined)return;
  if(at.equals(AbyssHighFall.CITY_GATE)&&l.getBlockState(at).is(Blocks.LODESTONE)){
   e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
   l.getChunk(DROP_X>>4,0);p.teleportTo(l,DROP_X+.5,FLOOR+1.12,.5,90,0);
   announce(p,"你穿过了深渊底层的城门。");return;
  }
  if(at.getX()==0&&at.getZ()==0&&at.getY()>=FLOOR+1&&(at.getY()-FLOOR-1)%STEP==0&&l.getBlockState(at).is(Blocks.CRYING_OBSIDIAN)){
   int f=(at.getY()-FLOOR-1)/STEP;
   if(f>=FLOORS)return;
   e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
   if(v.floor!=f||v.kills<3){announce(p,"回声未消散。须依次通过各层；当前 "+(v.floor+1)+" 层 "+v.kills+"/3。");return;}
   save(s,p.getUUID(),new Progress(v.points,f+1,0,true));p.swing(e.getHand(),true);
   announce(p,"第 "+(f+1)+" 层已通过。"+(f==FLOORS-1?"上屋顶可返回原世界。":"走边上的楼梯继续。"));return;
  }
  if(at.equals(new BlockPos(0,FLOOR+FLOORS*STEP+1,0))&&l.getBlockState(at).is(Blocks.LODESTONE)){
   e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
   if(v.floor<FLOORS){announce(p,"屋顶门只回应已通关全部九层的猎人。");return;}
   var dest=l.getServer().overworld();BlockPos home=dest.getSharedSpawnPos();
   var safe=dest.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,home);
   if(p.changeDimension(new DimensionTransition(dest,Vec3.atBottomCenterOf(safe),Vec3.ZERO,0,0,DimensionTransition.PLACE_PORTAL_TICKET))!=null){
    p.getPersistentData().putLong(GRACE,dest.getGameTime()+1200);announce(p,"你从黑塔回到了主世界。猎鬼积分仍留在恶魔世界。");
   }
  }
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void trade(PlayerInteractEvent.EntityInteract e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator()||
    !(e.getTarget() instanceof Villager v)||!v.getTags().contains(GUIDE)||p.distanceToSqr(v)>16||
    !(e.getLevel() instanceof ServerLevel l)||l.dimension()!=REALM)return;
  e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
  int role=v.getPersistentData().getInt("AbyssRole");var s=state(l);var run=progress(s,p.getUUID());
  if(role==0){announce(p,"还愿望着回去的猎人：从塔底往上，三只残影一层，摸中厅的黑印才算过。");return;}
  if(role==1){announce(p,"放弃的住民：我把灯点着就好。你要走，别在塔里打第二层之前忘了第一层。");return;}
  Item stock=role==2?Items.BREAD:role==3?Items.TORCH:Items.COOKED_BEEF;
  int amount=role==2?2:role==3?8:2,cost=role==2?3:role==3?2:6;
  String item=role==2?"面包 ×2":role==3?"火把 ×8":"熟肉 ×2";
  if(!p.isShiftKeyDown()){announce(p,item+" · "+cost+" 猎鬼积分 · 余额 "+run.points+"。蹲下交易，天使币无效。");return;}
  if(!run.joined||run.points<cost){announce(p,"猎鬼积分不足，天使币不收。");return;}
  var stack=new ItemStack(stock,amount);
  // Place the whole purchase in a single existing stack or empty slot, atomically.
  int slot=-1;
  for(int i=0;i<p.getInventory().items.size();i++){
   var a=p.getInventory().items.get(i);
   if(a.isEmpty()||ItemStack.isSameItemSameComponents(a,stack)&&a.getCount()+amount<=a.getMaxStackSize()){slot=i;break;}
  }
  if(slot<0){announce(p,"背包装不下，积分未扣。");return;}
  var existing=p.getInventory().items.get(slot);
  if(existing.isEmpty())p.getInventory().setItem(slot,stack);else existing.grow(amount);
  p.getInventory().setChanged();save(s,p.getUUID(),new Progress(run.points-cost,run.floor,run.kills,true));
  p.swing(e.getHand(),true);announce(p,"买到 "+item+"，剩余 "+(run.points-cost)+" 猎鬼积分。");
 }
 private static final int CHUNK_MIN=-4,GRID=8;
 private static void build(ServerLevel l,State s){
  int idx=s.built,cx=CHUNK_MIN+idx%GRID,cz=CHUNK_MIN+idx/GRID;
  l.getChunk(cx,cz);
  for(int dx=0;dx<16;dx++)for(int dz=0;dz<16;dz++){
   int x=cx*16+dx,z=cz*16+dz;
   if(Math.abs(x)>RADIUS||Math.abs(z)>RADIUS)continue;
   // Three distinct areas around the tower; trim to broad hexagonal corners.
   int ax=Math.abs(x),az=Math.abs(z);
   if(ax+az>91)continue;
   if(ax<4||az<4||Math.abs(ax-24)<2||Math.abs(az-24)<2)
    set(l,x,FLOOR,z,(x+z)%7==0?Blocks.POLISHED_DEEPSLATE:Blocks.DEEPSLATE_TILES);
   else set(l,x,FLOOR,z,((x*31+z*17)&3)==0?Blocks.BASALT:Blocks.BLACKSTONE);
   if(ax<=13&&az<=13)tower(l,x,z,ax,az);
   if((ax==53&&az<40||az==53&&ax<40)&&ax>3&&az>3){
    for(int y=1;y<=4;y++)set(l,x,FLOOR+y,z,y==4?Blocks.POLISHED_BLACKSTONE_BRICK_WALL:Blocks.POLISHED_BLACKSTONE_BRICKS);
   }
   if(ax>=14&&az>=7&&ax+az<79)house(l,x,z);
   if(Math.abs(x-DROP_X)<=3&&az<=3){
    set(l,x,FLOOR,z,Blocks.SCULK);for(int yy=243;yy<=250;yy++)set(l,x,yy,z,mud);
   }
   if((az==5&&x%11==0)||(ax==5&&z%11==0))set(l,x,FLOOR+1,z,Blocks.SOUL_LANTERN);
  }
  s.built++;s.setDirty();
 }
 private static void buildCitadel(ServerLevel dark,State s){
  if(dark.dimension()!=REALM)return;
  var plan=AbyssCitadelPlan.cells();int end=Math.min(s.citadel+384,plan.size());int ox=Integer.MIN_VALUE,oz=Integer.MIN_VALUE;
  for(;s.citadel<end;s.citadel++){
   var c=plan.get(s.citadel);int cx=c.x()>>4,cz=c.z()>>4;
   if(cx!=ox||cz!=oz){dark.getChunk(cx,cz);ox=cx;oz=cz;}
   var at=new BlockPos(c.x(),c.y(),c.z());
   // The upgrade never replaces an existing building, door, market, or a player's block.
   var before=dark.getBlockState(at);if(!before.isAir())continue;
   var b=switch(c.material()){
    case FOOTING->Blocks.BLACKSTONE;
    case WALL->Blocks.POLISHED_BLACKSTONE_BRICKS;
    case RIB->Blocks.POLISHED_BASALT;
    case TILE->Blocks.DEEPSLATE_TILES;
    case TINT->Blocks.TINTED_GLASS;
    case RUNE->Blocks.CRYING_OBSIDIAN;
    case LAMP->Blocks.SOUL_LANTERN;
   };
   dark.setBlock(at,b.defaultBlockState(),2);
  }
  s.setDirty();
  if(s.citadel==plan.size())com.mojang.logging.LogUtils.getLogger().info("GODONE_ABYSS_CITADEL_READY voxels={} span=107 height=124 preserved_original_blocks=true",plan.size());
 }
 private static void tower(ServerLevel l,int x,int z,int ax,int az){
  for(int f=0;f<=FLOORS;f++){
   int y=FLOOR+f*STEP;
   int priorStair=f%2==0?-9:9;boolean stairOpening=f>0&&Math.abs(x-priorStair)<=1&&Math.abs(z-(f%2==0?-4:4))<=2;
   if(!stairOpening)set(l,x,y,z,(ax>=12||az>=12)?Blocks.POLISHED_BLACKSTONE_BRICKS:Blocks.DEEPSLATE_TILES);
   if(f==FLOORS){if(ax==13||az==13)set(l,x,y+1,z,Blocks.POLISHED_BLACKSTONE_BRICK_WALL);continue;}
   if(ax==13||az==13){
    for(int i=1;i<STEP;i++){
     boolean door=(f==0&&ax<3&&az==13&&i<=4);
     boolean window=((ax==13&&z%5==0)||(az==13&&x%5==0))&&i>4&&i<8;
     if(!door&&!window)set(l,x,y+i,z,(x+z+i+f)%11==0?Blocks.CRACKED_DEEPSLATE_BRICKS:Blocks.POLISHED_BLACKSTONE_BRICKS);
    }
   }
   int stairX=f%2==0?9:-9;int step=f%2==0?z+5:5-z;
   if(step>=1&&step<=10&&Math.abs(x-stairX)<=1){
    var stair=Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,f%2==0?Direction.SOUTH:Direction.NORTH);
    l.setBlock(new BlockPos(x,y+step,z),stair,2);
   }
   if(ax==8&&az==8)set(l,x,y+1,z,Blocks.SOUL_LANTERN);
   if(x==0&&z==0)set(l,x,y+1,z,Blocks.CRYING_OBSIDIAN);
  }
  if(x==0&&z==0)set(l,x,FLOOR+FLOORS*STEP+1,z,Blocks.LODESTONE);
 }
 private static void house(ServerLevel l,int x,int z){
  int xx=Math.floorMod(x+4,13)-4,zz=Math.floorMod(z+4,14)-4;
  long style=(Math.floorDiv(x+4,13)*19L+Math.floorDiv(z+4,14)*13L)&3;
  int depth=style==1?4:3,height=style==2?6:4;
  if(Math.abs(xx)>4||Math.abs(zz)>depth||Math.abs(Math.abs(x)-24)<3||Math.abs(Math.abs(z)-24)<3)return;
  set(l,x,FLOOR,z,Blocks.DARK_OAK_PLANKS);
  boolean wall=Math.abs(xx)==4||Math.abs(zz)==depth;
  if(wall)for(int h=1;h<=height;h++){
   if(xx==0&&Math.abs(zz)==depth&&h<3)continue;
   boolean window=h==2&&(Math.abs(xx)==2||Math.abs(zz)==2);
   set(l,x,FLOOR+h,z,window?Blocks.TINTED_GLASS:style==0?Blocks.COBBLED_DEEPSLATE:Blocks.BLACKSTONE);
  }
  int roof=height+1+(4-Math.abs(xx))/2;
  set(l,x,FLOOR+roof,z,style==3?Blocks.DARK_OAK_PLANKS:Blocks.DEEPSLATE_TILES);
  if(xx==0&&Math.abs(zz)==2)set(l,x,FLOOR+1,z,Blocks.SOUL_LANTERN);
 }
 private static void set(ServerLevel l,int x,int y,int z,Block b){l.setBlock(new BlockPos(x,y,z),b.defaultBlockState(),2);}
 private static void citizens(ServerLevel l,State s){
  int i=0;
  for(int[] q:new int[][]{{4,8},{-4,9},{7,3},{-7,3},{7,-3},{-7,-3},{5,16},{-5,16},{3,-8}}){
   var at=new BlockPos(q[0],FLOOR+1,q[1]);l.getChunkAt(at);
   var v=EntityType.VILLAGER.create(l);if(v!=null){
    v.addTag(GUIDE);v.getPersistentData().putInt("AbyssRole",i%5);v.setPersistenceRequired();
    v.setCustomName(Component.literal(new String[]{"执灯猎人","留城住民","炉饼商贩","灯油铺","守夜厨师"}[i%5]));
    v.moveTo(q[0]+.5,FLOOR+1,q[1]+.5,0,0);l.addFreshEntity(v);
   }
   i++;
  }
  s.citizens=true;s.setDirty();
 }
 @SubscribeEvent(priority=EventPriority.HIGH) public static void breakTower(BlockEvent.BreakEvent e){
  if(e.getLevel() instanceof ServerLevel l&&l.dimension()==REALM&&!e.getPlayer().isCreative()&&
    Math.abs(e.getPos().getX())<=13&&Math.abs(e.getPos().getZ())<=13&&e.getPos().getY()>=FLOOR&&e.getPos().getY()<=FLOOR+FLOORS*STEP+1)e.setCanceled(true);
 }
 @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent e){
  if(!(e.getEntity() instanceof ServerPlayer p))return;
  var s=p.getServer();if(s==null)return;
  if(p.getPersistentData().contains("GodoneAbyssRoofStart"))endRoof(p);
  var live=LIVE.get(s);if(live==null)return;
  var h=live.hunts.remove(p.getUUID());
  var over=s.overworld();if(h!=null)endHunt(over,h,over.getEntity(h.mob),p,"logout",over.getGameTime());
 }
 @SubscribeEvent public static void stop(ServerStoppingEvent e){
  var s=e.getServer();var rt=LIVE.remove(s);if(rt==null)return;
  var over=s.overworld();
  for(var h:rt.hunts.values())endHunt(over,h,over.getEntity(h.mob),over.getEntity(h.person) instanceof LivingEntity p?p:null,"server_stop",over.getGameTime());
 }
}

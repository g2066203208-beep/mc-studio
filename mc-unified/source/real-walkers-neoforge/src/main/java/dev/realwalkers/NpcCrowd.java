package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.*;
import dev.realwalkers.territory.*;
import static dev.realwalkers.NpcCrowdRules.Kind.*;
import static dev.realwalkers.NpcPerformance.Action.*;
import static dev.realwalkers.NpcPerformance.Mood.*;

@EventBusSubscriber(modid="realwalkers")
public final class NpcCrowd{
 private static final int MAX_EVENTS=8,MAX_CANDIDATES=28,MAX_PATH_PROBES=3;
 private static final Map<ServerLevel,City> LEVELS=new WeakHashMap<>();
 private record Spot(BlockPos pos,int sector){}
 private static final class Scene{
  final NpcCrowdRules.Kind kind;final BlockPos at;final UUID primary,secondary;final String town;final long begun;
  final boolean routeX;long end,nextVoice;int line;
  final Set<UUID> refused=new HashSet<>();final List<Spot> spots;
  Scene(ServerLevel l,NpcCrowdRules.Kind k,BlockPos pos,LivingEntity a,LivingEntity b,String city){
   kind=k;at=pos.immutable();primary=a.getUUID();secondary=b==null?null:b.getUUID();town=city;begun=l.getGameTime();
   end=begun+k.duration;nextVoice=begun+34;
   routeX=a.getDirection().getAxis()==Direction.Axis.X;spots=spots(l,this);
  }
 }
 private static final class Watch{
  final Walker person;final Scene scene;final Spot spot;final long stop;long next,arrival;
  Watch(Walker p,Scene s,Spot target,long now){
   person=p;scene=s;spot=target;stop=Math.min(s.end,now+220+Math.floorMod(p.getUUID().hashCode(),170));next=now+60;
  }
 }
 private static final class City{
  final List<Scene> scenes=new ArrayList<>();final Map<UUID,Watch> watches=new LinkedHashMap<>();
  final Map<UUID,Long> debounce=new HashMap<>();
 }
 public static boolean owns(Walker p){
  if(!(p.level() instanceof ServerLevel l))return false;var c=LEVELS.get(l);
  if(c==null)return false;var w=c.watches.get(p.getUUID());return w!=null&&w.person==p;
 }
 private static boolean eligible(Walker w){
  return w.isAlive()&&!w.isSleeping()&&!w.isPassenger()&&!w.isVehicle()&&!w.isLawfullyRestrained()&&!w.isInWater()&&
   !w.isUsingItem()&&!w.greetingActive()&&w.getTarget()==null&&w.getHealth()>w.getMaxHealth()*.45&&
   !CityGateGuards.ownsMotion(w)&&!CityPatrols.ownsMotion(w)&&!JusticePrecinct.owns(w)&&!CityGateInspection.yields(w)&&
   !CitySafety.ownsMotion(w)&&!RoadTravelers.ownsMotion(w)&&!FactionRoadPedestrians.ownsMotion(w)&&
   !FactionRoadHandcart.ownsMotion(w)&&!FactionNightCamp.ownsMotion(w)&&!NpcPhysicalShopping.ownsMotion(w)&&
   !NpcShelfRestock.ownsMotion(w)&&!dev.realwalkers.shelf.NativeShelfRefill.ownsMotion(w)&&TownResidentDay.mayWatch(w);
 }
 private static boolean human(LivingEntity e){return e instanceof Walker||e instanceof ServerPlayer p&&!p.isSpectator()&&!p.isCreative();}
 private static boolean available(LivingEntity e){return e.isAlive()&&!e.isSleeping()&&!e.isSpectator();}
 private static boolean close(BlockPos p,Vec3 v,double radius){return p.closerToCenterThan(v,radius);}
 private static void sayNearby(ServerLevel l,BlockPos at,String message){
  for(var p:l.players())if(close(at,p.position(),16))p.sendSystemMessage(Component.literal(message));
 }
 public static boolean speech(ServerLevel l,LivingEntity speaker,BlockPos podium){
  return human(speaker)&&available(speaker)&&close(podium,speaker.position(),3.7)&&publish(l,SPEECH,podium,speaker,null);
 }
 /** An unmodified lectern still reads normally. Sneak-use an existing lectern holding a book to announce a speech. */
 @SubscribeEvent(priority=EventPriority.LOW) public static void podium(PlayerInteractEvent.RightClickBlock e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||!p.isShiftKeyDown()||!e.getItemStack().isEmpty()||
   !(e.getLevel() instanceof ServerLevel l)||!(l.getBlockEntity(e.getPos()) instanceof LecternBlockEntity stand)||stand.getBook().isEmpty())return;
  if(!speech(l,p,e.getPos()))return;
  e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);p.swing(e.getHand(),true);
  p.displayClientMessage(Component.literal("开始演讲。离开讲台，围观的人会自行散开。"),true);
 }
 @SubscribeEvent(priority=EventPriority.LOWEST) public static void impact(LivingDamageEvent.Post e){
  var victim=e.getEntity();if(!human(victim)||!(victim.level() instanceof ServerLevel l)||e.getNewDamage()<1)return;
  var source=e.getSource();
  if(source.getEntity() instanceof LivingEntity rival&&human(rival)&&rival!=victim){
   publish(l,FIGHT,victim.blockPosition(),victim,rival);return;
  }
  if(e.getNewDamage()>=3&&(source.is(DamageTypes.FALL)||source.is(DamageTypes.FALLING_BLOCK)||
       source.is(DamageTypeTags.IS_FIRE)||source.is(DamageTypeTags.IS_DROWNING)))
   publish(l,ACCIDENT,victim.blockPosition(),victim,null);
 }
 @SubscribeEvent public static void noticeArgument(EntityTickEvent.Post event){
  if(!(event.getEntity() instanceof Walker w)||!(w.level() instanceof ServerLevel l)||(w.tickCount+w.getId())%103!=0||
    !eligible(w)||owns(w)||w.getDeltaMovement().horizontalDistanceSqr()>.014||
    l.players().stream().noneMatch(p->p.distanceToSqr(w)<25*25))return;
  var other=l.getEntitiesOfClass(Walker.class,w.getBoundingBox().inflate(1.5,.5,1.5),n->n.getId()>w.getId()&&eligible(n)&&!owns(n)
    &&n.distanceToSqr(w)<3.1&&w.hasLineOfSight(n)&&n.getDeltaMovement().horizontalDistanceSqr()<=.014&&
      (n.getNavigation().getPath()!=null||w.getNavigation().getPath()!=null)).stream().findFirst().orElse(null);
  if(other!=null&&Social.plan(w,other).relation()==Social.Relation.AVOID&&Social.plan(other,w).relation()==Social.Relation.AVOID){
   if(publish(l,ARGUMENT,w.blockPosition(),w,other)){
    w.getLookControl().setLookAt(other,30,20);other.getLookControl().setLookAt(w,30,20);
    NpcPerformanceRuntime.play(w,DISAGREE,STERN,3);NpcPerformanceRuntime.play(other,EXPLAIN,CONCERNED,6);
   }
  }
 }
 private static boolean publish(ServerLevel l,NpcCrowdRules.Kind k,BlockPos pos,LivingEntity a,LivingEntity b){
  if(l!=l.getServer().overworld()||!l.hasChunkAt(pos))return false;
  String town=WantedWarrants.location(l,pos);if(town.isBlank())return false;
  var c=LEVELS.computeIfAbsent(l,key->new City());long now=l.getGameTime();
  for(var it=c.scenes.iterator();it.hasNext();){
   var s=it.next();
   if(!s.at.closerThan(pos,6)||!s.town.equals(town))continue;
   if(s.kind==FIGHT&&k==FIGHT){s.end=Math.min(s.begun+460,Math.max(s.end,now+145));return false;}
   if(k==FIGHT&&s.kind==ARGUMENT){it.remove();continue;} // viewers back away when words turn to real hits
   if(s.kind==k)return false;
  }
  if(c.scenes.size()>=MAX_EVENTS||(!c.debounce.containsKey(a.getUUID())&&c.debounce.size()>=128)||
    (k!=FIGHT&&c.debounce.getOrDefault(a.getUUID(),-1L)>now))return false;
  var scene=new Scene(l,k,pos,a,b,town);
  if(scene.spots.isEmpty())return false;
  c.debounce.put(a.getUUID(),now+240);if(b!=null&&c.debounce.size()<128)c.debounce.put(b.getUUID(),now+240);
  c.scenes.add(scene);return true;
 }
 private static double segment(double px,double pz,double x,double z,double xx,double zz){
  double dx=xx-x,dz=zz-z,s=dx*dx+dz*dz;
  double f=s==0?0:Math.clamp(((px-x)*dx+(pz-z)*dz)/s,0,1);
  double ex=px-x-dx*f,ez=pz-z-dz*f;return ex*ex+ez*ez;
 }
 private static List<Spot> spots(ServerLevel l,Scene s){
  var road=new ArrayList<double[]>();
  var net=TerritoryHundredRuntime.roadNetwork(l.getServer());
  if(net.isPresent())for(var link:net.get().links()){
   var route=link.points();
   for(int i=1;i<route.size();i++){
    var a=route.get(i-1);var b=route.get(i);
    if(segment(s.at.getX(),s.at.getZ(),a.x(),a.z(),b.x(),b.z())<26*26)road.add(new double[]{a.x(),a.z(),b.x(),b.z()});
   }
  }
  var candidates=new ArrayList<Spot>();
  var traffic=l.getEntitiesOfClass(Entity.class,new AABB(s.at).inflate(s.kind.outer+4,5,s.kind.outer+4),NpcCrowd::vehicle);
  // Slots are spaced apart, with two opposite access corridors always reserved.
  for(int x=-s.kind.outer;x<=s.kind.outer;x++)for(int z=-s.kind.outer;z<=s.kind.outer;z++){
   if(((x|z)&1)!=0||!NpcCrowdRules.standing(s.kind,x,z,s.routeX))continue;
   int X=s.at.getX()+x,Z=s.at.getZ()+z;
   if(road.stream().anyMatch(v->segment(X,Z,v[0],v[1],v[2],v[3])<=49))continue;
   for(int y:new int[]{0,-1,1,-2,2}){
    var p=s.at.offset(x,y,z);if(!standing(l,p)||!s.town.equals(WantedWarrants.location(l,p)))continue;
    if(traffic.stream().anyMatch(v->close(p,v.position(),3.6)))continue;
    if(!clear(l,Vec3.atCenterOf(p).add(0,.8,0),Vec3.atCenterOf(s.at).add(0,.8,0)))continue;
    candidates.add(new Spot(p,NpcCrowdRules.sector(x,z)));break;
   }
  }
  return candidates.stream().sorted(Comparator.comparingDouble(q->q.pos.distSqr(s.at))).limit(56).toList();
 }
 private static boolean vehicle(Entity e){
  if(e instanceof net.minecraft.world.entity.vehicle.AbstractMinecart||e instanceof net.minecraft.world.entity.animal.horse.AbstractHorse)return true;
  String id=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
  return id.contains("cart")||id.contains("wagon")||id.contains("carriage");
 }
 private static boolean obstructed(ServerLevel l,BlockPos p){return !l.getEntitiesOfClass(Entity.class,new AABB(p).inflate(2.6,1,2.6),NpcCrowd::vehicle).isEmpty();}
 private static boolean standing(ServerLevel l,BlockPos p){
  if(!l.hasChunkAt(p)||!l.isEmptyBlock(p)||!l.isEmptyBlock(p.above()))return false;
  var support=l.getBlockState(p.below());
  return support.isFaceSturdy(l,p.below(),Direction.UP)&&support.getFluidState().isEmpty()&&
   !support.is(Blocks.MAGMA_BLOCK)&&!support.is(Blocks.SWEET_BERRY_BUSH)&&!support.is(Blocks.FIRE);
 }
 private static boolean clear(ServerLevel l,Vec3 from,Vec3 to){
  return l.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,CollisionContext.empty())).getType()==HitResult.Type.MISS;
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  if(e.getServer().getTickCount()%20!=0)return;
  var l=e.getServer().overworld();var c=LEVELS.get(l);if(c==null)return;long now=l.getGameTime();
  c.debounce.entrySet().removeIf(q->q.getValue()<now);
  c.scenes.removeIf(s->{
   if(now>=s.end||!l.hasChunkAt(s.at)||l.players().stream().noneMatch(p->close(s.at,p.position(),46)))return true;
   var actor=l.getEntity(s.primary);
   if(s.kind==SPEECH)return !(actor instanceof LivingEntity speaker)||!available(speaker)||!close(s.at,speaker.position(),4);
   if(s.kind==ARGUMENT){
    var other=l.getEntity(s.secondary);return actor==null||other==null||actor.distanceToSqr(other)>19;
   }
   return false;
  });
  for(var it=c.watches.values().iterator();it.hasNext();){
   var w=it.next();var p=w.person;
   if(now>=w.stop||!c.scenes.contains(w.scene)||!eligible(p)||!standing(l,w.spot.pos)||obstructed(l,w.spot.pos)){
    it.remove();
    if(p.isAlive()&&p.level()==l&&p.getTarget()==null&&!CitySafety.ownsMotion(p)&&!CityGateGuards.ownsMotion(p))p.getNavigation().stop();
    continue;
   }
   if(close(w.spot.pos,p.position(),1.35)){
    if(w.arrival==0){w.arrival=now;p.getNavigation().stop();perform(p,w.scene);}
    p.getLookControl().setLookAt(w.scene.at.getX()+.5,w.scene.at.getY()+1.1,w.scene.at.getZ()+.5,28,20);
    if(now>=w.next){perform(p,w.scene);w.next=now+58+Math.floorMod(p.getId(),42);}
   }else if(now>=w.next){
    if(w.arrival!=0||!route(p,w.spot)){it.remove();p.getNavigation().stop();continue;}
    w.next=now+55;
   }
  }
  if(c.scenes.isEmpty()){if(c.watches.isEmpty()&&c.debounce.isEmpty())LEVELS.remove(l);return;}
  if(e.getServer().getTickCount()%40!=0)return;
  for(var s:c.scenes){
   voice(l,s,now);
   int inScene=(int)c.watches.values().stream().filter(w->w.scene==s).count();
   if(inScene>=s.kind.cap||c.watches.size()>=36)continue;
   var box=new AABB(s.at).inflate(s.kind.notice,4,s.kind.notice);
   var people=l.getEntitiesOfClass(Walker.class,box,w->eligible(w)&&!c.watches.containsKey(w.getUUID())&&
      !s.primary.equals(w.getUUID())&&!w.getUUID().equals(s.secondary)&&!s.refused.contains(w.getUUID())&&
      s.town.equals(WantedWarrants.location(l,w.blockPosition()))).stream()
      .sorted(Comparator.comparingDouble(w->w.distanceToSqr(Vec3.atCenterOf(s.at)))).limit(MAX_CANDIDATES).toList();
   int added=0;
   for(var p:people){
    if(added>=2||inScene>=s.kind.cap||c.watches.size()>=36)break;
    var eyes=p.getEyePosition();
    if(!NpcCrowdRules.reaches(s.kind,p.distanceToSqr(Vec3.atCenterOf(s.at)),clear(l,eyes,Vec3.atCenterOf(s.at).add(0,.9,0))))continue;
    var reserved=c.watches.values().stream().filter(w->w.scene==s).map(w->w.spot).toList();
    var candidates=s.spots.stream().filter(q->standing(l,q.pos)&&NpcCrowdRules.canReserve(reserved.size(),
      (int)reserved.stream().filter(a->a.sector==q.sector).count(),c.watches.size(),s.kind)&&
      c.watches.values().stream().noneMatch(w->w.spot.pos.distSqr(q.pos)<3.2))
      .sorted(Comparator.comparingDouble(q->q.pos.distToCenterSqr(p.getX(),p.getY(),p.getZ()))).limit(MAX_PATH_PROBES).toList();
    boolean yes=false;
    for(var q:candidates)if(route(p,q)){c.watches.put(p.getUUID(),new Watch(p,s,q,now));yes=true;added++;inScene++;break;}
    if(!yes&&s.refused.size()<64)s.refused.add(p.getUUID());
   }
  }
 }
 private static boolean route(Walker p,Spot spot){
  var nav=p.getNavigation();
  if(nav instanceof GroundPathNavigation g){g.setCanOpenDoors(true);g.setCanPassDoors(true);}
  var path=nav.createPath(spot.pos,0);return path!=null&&path.canReach()&&nav.moveTo(path,.84);
 }
 private static void perform(Walker w,Scene s){
  int id=Math.floorMod(w.getUUID().hashCode()+w.tickCount/40,10);
  switch(s.kind){
   case SPEECH->NpcPerformanceRuntime.play(w,id%3==0?AGREE:LISTEN,FRIENDLY,id);
   case ACCIDENT->NpcPerformanceRuntime.play(w,INSPECT,CONCERNED,id);
   case ARGUMENT->NpcPerformanceRuntime.play(w,LISTEN_ALERT,id%3==0?STERN:CONCERNED,id);
   case FIGHT->NpcPerformanceRuntime.play(w,SCAN,CONCERNED,id);
  }
 }
 private static void voice(ServerLevel l,Scene s,long now){
  if(now<s.nextVoice||s.line>=2)return;s.nextVoice=now+85;
  String message=switch(s.kind){
   case SPEECH->"几名居民停下来听讲。";
   case ACCIDENT->"有人喊：先给出事的人留一条路。";
   case ARGUMENT->"路上两人起了争执。";
   case FIGHT->"有人喊：退开，别堵住守卫。";
  };
  var crowd=LEVELS.get(l);if(crowd==null||crowd.watches.values().stream().noneMatch(w->w.scene==s&&w.arrival!=0))return;
  s.line++;
  if(s.kind==SPEECH||s.kind==ACCIDENT||s.kind==FIGHT)
   l.playSound(null,s.at,SoundEvents.VILLAGER_AMBIENT,SoundSource.NEUTRAL,.55f,s.kind==SPEECH?1:.84f);
  sayNearby(l,s.at,message);
 }
 @SubscribeEvent public static void stop(ServerStoppingEvent e){
  LEVELS.keySet().removeIf(l->l.getServer()==e.getServer());
 }
}

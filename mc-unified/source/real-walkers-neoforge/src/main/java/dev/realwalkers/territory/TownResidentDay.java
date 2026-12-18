package dev.realwalkers.territory;

import java.util.*;
import dev.realwalkers.Walker;
import dev.realwalkers.LifeSquadRules;
import dev.realwalkers.work.WorkerInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A persistent role and bed per actual resident; calendar changes drive native movement and real work. */
@EventBusSubscriber(modid="realwalkers")
public final class TownResidentDay {
 private static final String KEY="GodoneTownDay";
 private static final Map<UUID,Resident> LOADED=new HashMap<>();
 private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
 private TownResidentDay(){}
 public enum Role { FARMER, SHOPKEEPER, PORTER, TRADESPERSON }
 public enum Period { SLEEP, PREPARE, WORK_AM, MIDDAY, WORK_PM, EVENING, RETURN }
 public record Assignment(String city,Role role,BlockPos bed,BlockPos homeStand,BlockPos workStand,BlockPos mealStand,BlockPos eveningStand,
     List<BlockPos> field,BlockPos supply,BlockPos delivery){public Assignment{field=List.copyOf(field);}}
 public static Period period(long tick,int offset){
  long t=Math.floorMod(tick-offset,24000L);
  if(t<650||t>=13700)return Period.SLEEP;
  if(t<1500)return Period.PREPARE;
  if(t<5350)return Period.WORK_AM;
  if(t<6800)return Period.MIDDAY;
  if(t<10800)return Period.WORK_PM;
  if(t<12300)return Period.EVENING;
  return Period.RETURN;
 }
 public static boolean bind(ServerLevel l,Walker w,Assignment a){
  if(!l.getServer().isSameThread()||w.level()!=l||!w.isAlive()||a.city().isBlank()||!( (Object)w instanceof WorkerInventory)||
    !l.hasChunkAt(a.bed())||!(l.getBlockState(a.bed()).getBlock() instanceof BedBlock)||
    l.getBlockState(a.bed()).getValue(BedBlock.PART)!=BedPart.HEAD||
    !a.homeStand().closerThan(a.bed(),3)||!safeStand(l,a.homeStand())||!safeStand(l,a.workStand())||
    !safeStand(l,a.mealStand())||!safeStand(l,a.eveningStand()))return false;
  if(a.role()==Role.FARMER&&(a.field().isEmpty()||a.field().size()>24||a.field().stream().anyMatch(p->!p.closerThan(a.workStand(),6))))return false;
  if(a.role()==Role.PORTER&&(a.supply().equals(a.delivery())||!hasBarrel(l,a.supply())||!hasBarrel(l,a.delivery())))return false;
  for(var r:LOADED.values())if(r.npc!=w&&r.level==l&&r.plan.bed().equals(a.bed()))return false;
  if(!TownChunkRoster.reserve(l,w,a))return false;
  var n=new CompoundTag();n.putString("City",a.city());n.putString("Role",a.role().name());n.putLong("Bed",a.bed().asLong());
  n.putLong("Home",a.homeStand().asLong());n.putLong("Work",a.workStand().asLong());n.putLong("Meal",a.mealStand().asLong());n.putLong("Evening",a.eveningStand().asLong());
  n.putLongArray("Field",a.field().stream().mapToLong(BlockPos::asLong).toArray());n.putLong("Supply",a.supply().asLong());n.putLong("Delivery",a.delivery().asLong());
  w.getPersistentData().put(KEY,n);register(w,l,n);return true;
 }
 public static boolean mayWatch(Walker w){
  var r=LOADED.get(w.getUUID());if(r==null||r.npc!=w)return true;
  var when=period(r.level.getDayTime(),r.stagger);
  return when==Period.MIDDAY||when==Period.EVENING;
 }
 public static String squadStatus(Walker w){
  var r=LOADED.get(w.getUUID());if(r==null||r.npc!=w)return "没有登记的住处或工作";
  if(r.resting)return "累了，回家休息 · 疲劳 "+r.fatigue+"/100";
  if(r.meeting!=null&&r.meeting.closerToCenterThan(w.position(),1.25))return "已到集合点 · 疲劳 "+r.fatigue+"/100";
  if(r.meeting!=null)return "正步行赴约 · 疲劳 "+r.fatigue+"/100";
  return (switch(r.current()){
   case SLEEP->"睡觉或休息";case PREPARE->"准备上工";case WORK_AM,WORK_PM->"在工作";
   case MIDDAY->"午饭时间";case EVENING->"自己的空闲时间";case RETURN->"准备回家";
  })+" · 疲劳 "+r.fatigue+"/100";
 }
 public static boolean canSocialize(Walker w){
  var r=LOADED.get(w.getUUID());return r!=null&&r.npc==w&&!r.resting&&r.fatigue<LifeSquadRules.TIRED&&r.current()==Period.EVENING&&
   w.isAlive()&&!w.isSleeping()&&!w.isUsingItem()&&!w.isOnFire()&&!w.isLawfullyRestrained()&&!w.isPassenger()&&w.getTarget()==null;
 }
 public static String squadInvite(Walker w){
  var r=LOADED.get(w.getUUID());
  if(r==null||r.npc!=w)return "我没有在这儿安顿下来。";
  if(w.isSleeping()||r.resting)return "我现在累了，要回家休息。";
  if(!w.isAlive()||w.isPassenger()||w.isLawfullyRestrained()||w.getTarget()!=null||
     w.isOnFire()||w.getHealth()<w.getMaxHealth()*.45f)return "现在不方便，过会儿再聊。";
  return "";
 }
 public static boolean arrivedForSquad(Walker w){
  var r=LOADED.get(w.getUUID());
  return r!=null&&r.npc==w&&!r.resting&&!w.isSleeping()&&r.arrived>=0&&r.meeting!=null&&r.meeting.closerToCenterThan(w.position(),1.25);
 }
 public static boolean ownsMotion(Walker w){var r=LOADED.get(w.getUUID());return r!=null&&r.npc==w&&r.busy;}
 private static boolean safeStand(ServerLevel l,BlockPos p){
  if(!l.hasChunkAt(p)||!l.isEmptyBlock(p)||!l.isEmptyBlock(p.above()))return false;
  var under=l.getBlockState(p.below());return under.isFaceSturdy(l,p.below(),Direction.UP);
 }
 private static boolean hasBarrel(ServerLevel l,BlockPos p){return l.hasChunkAt(p)&&l.getBlockEntity(p) instanceof BarrelBlockEntity;}
 private static void register(Walker w,ServerLevel l,CompoundTag n){
  try{
   var role=Role.valueOf(n.getString("Role"));var f=Arrays.stream(n.getLongArray("Field")).limit(24).mapToObj(BlockPos::of).toList();
   var a=new Assignment(n.getString("City"),role,BlockPos.of(n.getLong("Bed")),BlockPos.of(n.getLong("Home")),BlockPos.of(n.getLong("Work")),
       BlockPos.of(n.getLong("Meal")),BlockPos.of(n.getLong("Evening")),f,BlockPos.of(n.getLong("Supply")),BlockPos.of(n.getLong("Delivery")));
   LOADED.put(w.getUUID(),new Resident(l,w,a));
  }catch(IllegalArgumentException bad){LOG.warn("Ignored invalid resident routine for {}",w.getUUID());}
 }
 @SubscribeEvent public static void join(EntityJoinLevelEvent e){
  if(e.getLevel() instanceof ServerLevel l&&e.getEntity() instanceof Walker w&&w.getPersistentData().contains(KEY,Tag.TAG_COMPOUND))
   register(w,l,w.getPersistentData().getCompound(KEY));
 }
 @SubscribeEvent public static void leave(EntityLeaveLevelEvent e){
  if(e.getLevel() instanceof ServerLevel&&e.getEntity() instanceof Walker w){var r=LOADED.get(w.getUUID());if(r!=null&&r.npc==w)LOADED.remove(w.getUUID());}
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  if(e.getServer().getTickCount()%10!=0)return;
  for(var r:List.copyOf(LOADED.values()))if(r.level.getServer()==e.getServer())r.step();
 }
 private record HomeExit(BlockPos inside,BlockPos door,BlockPos outside){}
 private static final class Resident{
  final ServerLevel level;final Walker npc;final Assignment plan;final int stagger;
  Period last;long nextAction,nextPath,nextFatigue;boolean busy,resting;int fatigue;BlockPos previousGoal,meeting,lastMeetGoal,streetGoal;List<BlockPos> streetPath=List.of();int streetIndex;long arrived=-1,failedUntil,shopSince=-1;boolean atStock,leftHome; HomeExit homeExit;
  Resident(ServerLevel l,Walker w,Assignment a){
   level=l;npc=w;plan=a;stagger=Math.floorMod(w.getUUID().hashCode(),240);fatigue=Math.clamp(npc.getPersistentData().getInt("GodoneResidentFatigue"),0,100);
   resting=LifeSquadRules.needsRest(fatigue,npc.getPersistentData().getBoolean("GodoneResidentResting"));
   nextFatigue=l.getGameTime()+75+Math.floorMod(w.getUUID().hashCode(),50);
  }
  Period current(){
   var phase=period(level.getDayTime(),stagger);
   var work=LifeSquadRules.workday(Math.floorDiv(level.getDayTime(),24000),plan.role==Role.SHOPKEEPER||plan.role==Role.PORTER,npc.getUUID().hashCode());
   return !work&&(phase==Period.WORK_AM||phase==Period.WORK_PM)?Period.EVENING:phase;
  }
  void fatigueStep(long now,Period phase){
   if(now<nextFatigue)return;
   nextFatigue=now+(npc.getPersistentData().getBoolean("GodoneSpringResident")&&!resting?320:100);
   boolean home=plan.homeStand.closerToCenterThan(npc.position(),1.5);
   var effort=npc.isSleeping()?LifeSquadRules.Effort.SLEEP:(resting&&home)?LifeSquadRules.Effort.REST:
     meeting!=null||resting?LifeSquadRules.Effort.WALK:phase==Period.WORK_AM||phase==Period.WORK_PM?LifeSquadRules.Effort.WORK:
     home?LifeSquadRules.Effort.REST:LifeSquadRules.Effort.FREE;
   fatigue=LifeSquadRules.fatigue(fatigue,effort);
   resting=LifeSquadRules.needsRest(fatigue,resting);
   npc.getPersistentData().putInt("GodoneResidentFatigue",fatigue);
   npc.getPersistentData().putBoolean("GodoneResidentResting",resting);
  }
  void step(){
   if(npc.isRemoved()||!npc.isAlive()||npc.isPassenger()||npc.getTarget()!=null||NpcPhysicalShopping.ownsMotion(npc)||NpcShelfRestock.ownsMotion(npc)||dev.realwalkers.shelf.NativeShelfRefill.ownsMotion(npc)||
     FactionRoadPedestrians.ownsMotion(npc)||FactionRoadHandcart.ownsMotion(npc)){meeting=null;busy=false;return;}
   long now=level.getGameTime();var phase=current();busy=true;fatigueStep(now,phase);
   if(dev.realwalkers.NpcCrowd.owns(npc)&&mayWatch(npc)&&meeting==null&&!resting)return;
   if(last!=phase){
      last=phase;nextAction=now;nextPath=now;previousGoal=null;streetGoal=null;
      atStock=false;shopSince=-1;
      LOG.info("GODONE_RESIDENT_PHASE city={} resident={} role={} phase={} tick={}",plan.city,npc.getUUID(),plan.role,phase,level.getDayTime());
   }
   if(dev.realwalkers.InnVisits.localLunch(level,npc,plan.city(),phase==Period.MIDDAY&&!resting))return;
   if(resting&&phase!=Period.SLEEP){
    if(meeting!=null){meeting=null;previousGoal=null;nextPath=now;}
    if(plan.homeStand.closerToCenterThan(npc.position(),1.5)){
     leftHome=false;homeExit=null;npc.getNavigation().stop();return;
    }
    if(level.hasChunkAt(plan.homeStand)&&now>=nextPath){
     nextPath=now+40;var nav=npc.getNavigation();
     if(nav instanceof GroundPathNavigation g){g.setCanOpenDoors(true);g.setCanPassDoors(true);}
     if(npc.getPersistentData().getBoolean("GodoneSpringResident"))walkDistrict(plan.homeStand);
     else {var path=nav.createPath(plan.homeStand,0);if(path!=null&&path.canReach())nav.moveTo(path,.77);}
    }
    openDoorAhead();return;
   }
   boolean workShift=(phase==Period.WORK_AM||phase==Period.WORK_PM)&&plan.role==Role.TRADESPERSON;
   var rendezvous=dev.realwalkers.LifeSquad.rendezvous(level,npc,phase==Period.EVENING,workShift,plan.workStand);
   if(!Objects.equals(rendezvous,lastMeetGoal)){lastMeetGoal=rendezvous;arrived=-1;failedUntil=0;nextPath=now;}
   if(rendezvous!=null&&now>=failedUntil&&(arrived<0||now-arrived<240)){
    if(rendezvous.closerToCenterThan(npc.position(),1.25)){
     if(arrived<0){arrived=now;npc.getNavigation().stop();}
     meeting=rendezvous;return;
    }
    if(now>=nextPath){
     nextPath=now+40;var nav=npc.getNavigation();
     if(nav instanceof GroundPathNavigation g){g.setCanOpenDoors(true);g.setCanPassDoors(true);}
     var path=nav.createPath(rendezvous,0);
     if(path==null||!path.canReach()||!nav.moveTo(path,.9))failedUntil=now+160;
    }
    if(now>=failedUntil){meeting=rendezvous;openDoorAhead();return;}
   }
   if(meeting!=null){meeting=null;previousGoal=null;nextPath=now;}
   if(phase!=Period.SLEEP&&npc.isSleeping())npc.stopSleeping();
   var target=switch(phase){case SLEEP,PREPARE,RETURN->plan.homeStand;case WORK_AM,WORK_PM->plan.workStand;case MIDDAY->plan.mealStand;case EVENING->plan.eveningStand;};
   if((phase==Period.WORK_AM||phase==Period.WORK_PM)&&plan.role==Role.FARMER&&npc.getPersistentData().getBoolean("GodoneSpringResident")
      &&((WorkerInventory)(Object)npc).realwalkersWorkInventory().countItem(Items.WHEAT)>=4)target=plan.eveningStand;
   if((phase==Period.WORK_AM||phase==Period.WORK_PM)&&plan.role==Role.PORTER){
    var carry=npc.getMainHandItem();
    target=!carry.isEmpty()?plan.workStand:plan.mealStand;
   }
   boolean marketWork=(phase==Period.WORK_AM||phase==Period.WORK_PM)&&plan.role==Role.SHOPKEEPER&&
     npc.getPersistentData().getBoolean("GodoneSpringResident");
   if(marketWork&&atStock)target=plan.eveningStand;
   if(target.equals(plan.homeStand)&&target.closerToCenterThan(npc.position(),1.5)){leftHome=false;homeExit=null;}
   if(phase==Period.SLEEP&&npc.isSleeping())return;
   if(!target.closerToCenterThan(npc.position(),1.4)){
    if(now>=nextPath){
      nextPath=now+40;
      var nav=npc.getNavigation();if(nav instanceof GroundPathNavigation g){g.setCanOpenDoors(true);g.setCanPassDoors(true);}
      if(npc.getPersistentData().getBoolean("GodoneSpringResident")){
       if(!target.equals(plan.homeStand)&&!leftHome&&plan.homeStand.closerToCenterThan(npc.position(),13)&&walkOutOfHome())return;
       walkDistrict(target);
      }
     else if(!target.equals(previousGoal)||nav.isDone()){previousGoal=target;nav.moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,.88);}
    }
    openDoorAhead();
    return;
   }
   npc.getNavigation().stop();
   if(now<nextAction)return;
   nextAction=now+60;
   switch(phase){
    case SLEEP->{
     if(level.hasChunkAt(plan.bed)&&plan.bed.closerToCenterThan(npc.position(),2.8)){
      var b=level.getBlockState(plan.bed);if(b.getBlock() instanceof BedBlock&&!b.getValue(BedBlock.OCCUPIED)){
        npc.startSleeping(plan.bed);
        LOG.info("GODONE_RESIDENT_SLEPT city={} resident={} bed={}",plan.city,npc.getUUID(),plan.bed);
      }
     }
    }
    case WORK_AM,WORK_PM->{
     if(plan.role==Role.FARMER){if(target.equals(plan.workStand))harvest();else depositCrop();}
     if(plan.role==Role.PORTER)transfer();
     if(plan.role==Role.TRADESPERSON){
      if(npc.getPersistentData().getBoolean("GodoneSpringResident"))marketBread();
      else dev.realwalkers.TownCivilLife.bakeAtWork(npc,level,plan.workStand);
     }
     if(marketWork)inspectShop(now);
    }
    case MIDDAY->takeMeal();
    case EVENING->{
     if(plan.role==Role.FARMER)depositCrop();
     var people=level.getEntitiesOfClass(Walker.class,npc.getBoundingBox().inflate(2.2),w->w!=npc&&w.isAlive()&&!w.isSleeping());
     if(!people.isEmpty())npc.getLookControl().setLookAt(people.getFirst(),30,20);
    }
    default->{}
   }
  }
  boolean walkOutOfHome(){
   if(homeExit==null&&level.canSeeSky(npc.blockPosition())){leftHome=true;return false;}
   var nav=npc.getNavigation();
   if(homeExit==null){
    int best=Integer.MAX_VALUE;
    for(var raw:BlockPos.withinManhattan(plan.homeStand,11,0,11)){
     if(raw.distManhattan(plan.homeStand)>11||!level.hasChunkAt(raw))continue;
     var state=level.getBlockState(raw);
     if(!state.is(BlockTags.WOODEN_DOORS)||!(state.getBlock() instanceof DoorBlock)||
        state.getValue(DoorBlock.HALF)!=net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER)continue;
     for(var d:List.of(state.getValue(DoorBlock.FACING),state.getValue(DoorBlock.FACING).getOpposite())){
      var in=raw.relative(d.getOpposite());var out=raw.relative(d);
      if(!safeStand(level,in)||!safeStand(level,out)||level.canSeeSky(in))continue;
      var clear=out.relative(d);
      // New family porches extend two cells beyond the actual door.
      var open=clear.relative(d);
      if(!level.canSeeSky(out)&&(!level.hasChunkAt(clear)||!level.canSeeSky(clear))
          &&(!npc.getPersistentData().getBoolean("GodoneSpringResident")||!safeStand(level,clear)
             ||!safeStand(level,open)||!level.canSeeSky(open)))continue;
      int score=in.distManhattan(plan.homeStand);
      if(score>=best)continue;
      var trial=nav.createPath(in,0);
      if(trial!=null&&trial.canReach()){best=score;homeExit=new HomeExit(in,raw.immutable(),out);}
     }
    }
    if(homeExit==null)return false;
   }
   if(homeExit.outside.closerToCenterThan(npc.position(),.95)){
    leftHome=true;homeExit=null;streetGoal=null;nav.stop();return false;
   }
   if(homeExit.inside.closerToCenterThan(npc.position(),1.15)||homeExit.door.closerToCenterThan(npc.position(),1.6)){
    var state=level.getBlockState(homeExit.door);
    if(state.getBlock() instanceof DoorBlock d&&!state.getValue(DoorBlock.OPEN))d.setOpen(npc,level,state,homeExit.door,true);
    var path=nav.createPath(homeExit.outside,0);
    if(path!=null&&path.canReach()&&nav.moveTo(path,.85))return true;
   }
   if(!nav.isDone()){openDoorAhead();return true;}
   var path=nav.createPath(homeExit.inside,0);
   if(path!=null&&path.canReach()&&nav.moveTo(path,.85)){openDoorAhead();return true;}
   homeExit=null;return false;
  }
  void walkDistrict(BlockPos target){
   var nav=npc.getNavigation();
   if(!target.equals(streetGoal)){
    streetGoal=target;streetIndex=0;streetPath=List.of();nav.stop();
    if(level.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator world){
      if(plan.role==Role.SHOPKEEPER||plan.role==Role.TRADESPERSON||plan.role==Role.PORTER)
       streetPath=world.marketWalk(level.getSeed(),plan.city,npc.blockPosition(),target);
      if(streetPath.isEmpty())streetPath=world.neighborhoodStreets(level.getSeed(),plan.city,npc.blockPosition(),target);
    }
   }
   if(!nav.isDone())return;
   if(target.closerToCenterThan(npc.position(),25)){
     var direct=nav.createPath(target,0);
     if(direct!=null&&direct.canReach()&&nav.moveTo(direct,.88))return;
   }
   while(streetIndex<streetPath.size()&&streetPath.get(streetIndex).closerToCenterThan(npc.position(),2.1))streetIndex++;
   // Prefer the nearest forward road node that has a real walkable path; don't step into unloaded terrain.
   for(int i=Math.min(streetIndex+1,streetPath.size()-1);i>=streetIndex;i--){
     var way=streetPath.get(i);if(!level.hasChunkAt(way)||!way.closerToCenterThan(npc.position(),29))continue;
     var path=nav.createPath(way,0);
     if(path!=null&&path.canReach()&&nav.moveTo(path,.88)){streetIndex=i;return;}
   }
  }
  void inspectShop(long now){
   if(shopSince<0){
    shopSince=now;
    LOG.info("GODONE_MARKET_STAFF_ARRIVE resident={} duty={} position={}",
      npc.getUUID(),atStock?"STOCK":"COUNTER",npc.blockPosition());
   }
   var pin=atStock?plan.supply:plan.delivery;
   if(level.hasChunkAt(pin))npc.getLookControl().setLookAt(pin.getX()+.5,pin.getY()+.5,pin.getZ()+.5);
   if(now-shopSince<(atStock?100:250+Math.floorMod(npc.getUUID().hashCode(),180)))return;
   // A stock check is not a sale. Empty barrels stay empty, and there is no free replenishment.
   if(atStock&&hasBarrel(level,plan.supply)){
    var stock=(BarrelBlockEntity)level.getBlockEntity(plan.supply);
    int units=0;
    for(int i=0;i<stock.getContainerSize();i++)units+=stock.getItem(i).getCount();
    npc.swing(InteractionHand.MAIN_HAND);
    LOG.debug("Market worker {} checked {} real units",npc.getUUID(),units);
   }
   atStock=!atStock;shopSince=-1;nextPath=now;
  }
  void marketBread(){
   if(!hasBarrel(level,plan.supply)||!plan.supply.closerToCenterThan(npc.position(),6))return;
   var bin=(BarrelBlockEntity)level.getBlockEntity(plan.supply);
   var bag=((WorkerInventory)(Object)npc).realwalkersWorkInventory();
   if(bag.countItem(Items.WHEAT)<3){
    for(int i=0;i<bin.getContainerSize();i++)if(bin.getItem(i).is(Items.WHEAT)&&bin.getItem(i).getCount()>=3){
     var cargo=bin.getItem(i).copyWithCount(3);
     if(bag.canAddItem(cargo)){var taken=bin.removeItem(i,3);var leftover=bag.addItem(taken);
      if(!leftover.isEmpty()){var old=bin.getItem(i);bin.setItem(i,leftover.copyWithCount(old.getCount()+leftover.getCount()));}
      bin.setChanged();bag.setChanged();}break;
    }
   }
   if(dev.realwalkers.TownCivilLife.bakeAtWork(npc,level,plan.workStand)){
    var bread=new ItemStack(Items.BREAD);
    if(bag.countItem(Items.BREAD)>1)for(int i=0;i<bin.getContainerSize();i++){
     var b=bin.getItem(i);
     if(!b.isEmpty()&&(!b.is(Items.BREAD)||b.getCount()>=b.getMaxStackSize()))continue;
     for(int j=0;j<bag.getContainerSize();j++)if(bag.getItem(j).is(Items.BREAD)){
      bag.removeItem(j,1);bin.setItem(i,bread.copyWithCount(1+b.getCount()));bin.setChanged();bag.setChanged();return;
     }
    }
   }
  }
  void takeMeal(){
   if(!npc.getMainHandItem().isEmpty()||npc.isUsingItem())return;
   var bag=((WorkerInventory)(Object)npc).realwalkersWorkInventory();
   for(int i=0;i<bag.getContainerSize();i++){
    var item=bag.getItem(i);
    if(!item.isEmpty()&&item.has(net.minecraft.core.component.DataComponents.FOOD)){
      npc.setItemInHand(InteractionHand.MAIN_HAND,bag.removeItem(i,1));npc.startUsingItem(InteractionHand.MAIN_HAND);
      LOG.info("GODONE_RESIDENT_MEAL resident={} item={}",npc.getUUID(),item.getItem());return;
    }
   }
  }
  void harvest(){
   var bag=((WorkerInventory)(Object)npc).realwalkersWorkInventory();
   for(var p:plan.field){
    if(!level.hasChunkAt(p)||!p.closerToCenterThan(npc.getEyePosition(),4))continue;
    var s=level.getBlockState(p);if(!(s.getBlock() instanceof CropBlock crop)||!crop.isMaxAge(s))continue;
    // Only actual drops that fit are accepted; do not clear a field into a full backpack.
    var drops=Block.getDrops(s,level,p,null,npc,ItemStack.EMPTY);
    if(drops.isEmpty()||drops.stream().anyMatch(d->!bag.canAddItem(d)))continue;
    int vacant=0;for(int i=0;i<bag.getContainerSize();i++)if(bag.getItem(i).isEmpty())vacant++;
    if(vacant<drops.size())return;
    Item seed=s.is(Blocks.WHEAT)?Items.WHEAT_SEEDS:s.is(Blocks.BEETROOTS)?Items.BEETROOT_SEEDS:s.is(Blocks.POTATOES)?Items.POTATO:s.is(Blocks.CARROTS)?Items.CARROT:null;
    var seedDrop=seed==null?null:drops.stream().filter(d->d.is(seed)).findFirst().orElse(null);
    if(seedDrop==null||!level.setBlock(p,crop.defaultBlockState(),Block.UPDATE_ALL))continue;
    seedDrop.shrink(1);for(var d:drops)if(!d.isEmpty())bag.addItem(d);bag.setChanged();
    npc.getLookControl().setLookAt(p.getX()+.5,p.getY()+.5,p.getZ()+.5);npc.swing(InteractionHand.MAIN_HAND);
    LOG.info("GODONE_RESIDENT_HARVEST resident={} crop={}",npc.getUUID(),p);return;
   }
  }
  void depositCrop(){
   var pos=plan.delivery;
   if(!pos.closerToCenterThan(npc.getEyePosition(),3)||!hasBarrel(level,pos))return;
   var b=(BarrelBlockEntity)level.getBlockEntity(pos);var bag=((WorkerInventory)(Object)npc).realwalkersWorkInventory();
   for(int i=0;i<bag.getContainerSize();i++){
    var source=bag.getItem(i);if(!source.is(Items.WHEAT)&&!source.is(Items.CARROT)&&!source.is(Items.POTATO)&&!source.is(Items.BEETROOT))continue;
    for(int j=0;j<b.getContainerSize();j++){
     var slot=b.getItem(j);
     if(!slot.isEmpty()&&(!ItemStack.isSameItemSameComponents(source,slot)||slot.getCount()>=slot.getMaxStackSize()))continue;
     var part=bag.removeItem(i,1);b.setItem(j,part.copyWithCount(slot.getCount()+1));b.setChanged();
     npc.swing(InteractionHand.MAIN_HAND);
     LOG.info("GODONE_RESIDENT_FARM_DELIVERY resident={} crate={} item={}",npc.getUUID(),pos,part.getItem());return;
    }
   }
  }
  void transfer(){
    var held=npc.getMainHandItem();
    var pos=held.isEmpty()?plan.supply:plan.delivery;
    if(!pos.closerToCenterThan(npc.getEyePosition(),3)||!hasBarrel(level,pos))return;
    var b=(BarrelBlockEntity)level.getBlockEntity(pos);
    for(int i=0;i<b.getContainerSize();i++){
      var slot=b.getItem(i);
      if(held.isEmpty()&&slot.is(Items.WHEAT)){
       npc.setItemInHand(InteractionHand.MAIN_HAND,b.removeItem(i,1));b.setChanged();npc.swing(InteractionHand.MAIN_HAND);return;
      }
      if(!held.isEmpty()&&held.is(Items.WHEAT)&&(slot.isEmpty()||(ItemStack.isSameItemSameComponents(slot,held)&&slot.getCount()<slot.getMaxStackSize()))){
       b.setItem(i,held.copyWithCount(slot.getCount()+1));b.setChanged();npc.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
       LOG.info("GODONE_RESIDENT_DELIVERY resident={} target={}",npc.getUUID(),pos);return;
      }
    }
  }
  void openDoorAhead(){
   var next=npc.getNavigation().getPath();if(next==null||next.isDone())return;
   var p=next.getNextNodePos();if(!level.hasChunkAt(p)||!p.closerToCenterThan(npc.position(),1.6))return;
   var a=level.getBlockState(p);
   if(a.is(BlockTags.WOODEN_DOORS)&&a.getBlock() instanceof DoorBlock door&&!a.getValue(DoorBlock.OPEN))
       door.setOpen(npc,level,a,p,true);
  }
 }
}

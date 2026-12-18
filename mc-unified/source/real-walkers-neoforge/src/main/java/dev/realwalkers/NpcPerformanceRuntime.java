package dev.realwalkers;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import dev.realwalkers.territory.*;
import static dev.realwalkers.NpcPerformance.Action.*;
import static dev.realwalkers.NpcPerformance.Mood.*;

@EventBusSubscriber(modid="realwalkers")
public final class NpcPerformanceRuntime {
 private static final NpcPerformance.Part[] PARTS=NpcPerformance.Part.values();
 private static final NpcPerformance.Action[] IDLE={BREATHE,SHIFT_WEIGHT,LOOK_AROUND,STRETCH,COMPOSE};
 private static final NpcPerformance.Action[] SHOP={OFFER,INSPECT,COUNT,THANK};
 private static final NpcPerformance.Action[] WORK={COUNT,WRAP,WIPE,CHECK_EQUIPMENT,INSPECT};
 private static final NpcPerformance.Action[] WATCH={SCAN,LISTEN_ALERT,CHECK_EQUIPMENT,LOOK_AROUND};
 private static final NpcPerformance.Action[] SOCIAL={EXPLAIN,LISTEN,AGREE,DISAGREE,THANK,BECKON};
 private static final NpcPerformance.Action[] SICK={RECOVER,COMPOSE,LISTEN_ALERT};
 @SubscribeEvent public static void tick(EntityTickEvent.Post event){
  if(!(event.getEntity() instanceof Walker w)||!(w.level() instanceof ServerLevel l)||!w.isAlive()||(w.tickCount+w.getId())%16!=0)return;
  if(w.isSleeping()||w.isPassenger()||w.isLawfullyRestrained()||w.isInWater()||w.isInvisible())return;
  long now=l.getGameTime(),current=w.npcPerformance();int code=NpcPerformance.unpack(current);
  for(var part:PARTS)if(NpcPerformance.active(w.npcPerformancePart(part),now))return;
  if(code!=0&&now-NpcPerformance.start(current)<NpcPerformance.duration(code)+13)return;
  var audience=l.players().stream().filter(p->!p.isSpectator()&&p.distanceToSqr(w)<38*38).findFirst().orElse(null);
  if(audience==null)return;
  var rnd=w.getRandom();var mood=CALM;
  NpcPerformance.Action[] pool=IDLE;
  if(w.greetingActive()){pool=SOCIAL;mood=FRIENDLY;}
  else if(CityPatrols.ownsMotion(w)||CityGateGuards.ownsMotion(w)){pool=WATCH;mood=STERN;}
  else if(NpcPhysicalShopping.ownsMotion(w)){pool=SHOP;mood=CALM;}
  else if(NpcShelfRestock.ownsMotion(w)||TownResidentDay.ownsMotion(w)){pool=WORK;mood=CALM;}
  if(w.getHealth()<w.getMaxHealth()*.6f){pool=SICK;mood=TIRED;}
  else if(SettlementMap.get(l).settlementAt(w.chunkPosition()).map(town ->
      TownReputation.standing(TownReputation.publicStanding(l,town,audience.getUUID()),
        TownReputation.personalStanding(l,town,w.getUUID(),audience.getUUID()))<=-35).orElse(false))mood=CONCERNED;
  if(pool==IDLE&&(w.getDeltaMovement().horizontalDistanceSqr()>.006||rnd.nextInt(4)!=0))return;
  var main=pool[rnd.nextInt(pool.length)];int rhythm=rnd.nextInt(10);
  play(w,main,mood,rhythm);
  if(pool==SHOP){part(w,NpcPerformance.Part.HEAD,INSPECT,mood,rhythm,0);part(w,NpcPerformance.Part.FACE,THANK,FRIENDLY,rhythm,4);}
  else if(pool==WATCH){part(w,NpcPerformance.Part.HEAD,SCAN,mood,rhythm,0);part(w,NpcPerformance.Part.BODY,CHECK_EQUIPMENT,mood,rhythm,0);}
  else if(pool==SOCIAL){part(w,NpcPerformance.Part.HEAD,AGREE,mood,rhythm,5);part(w,NpcPerformance.Part.FACE,EXPLAIN,mood,rhythm,0);}
 }
 public static void play(Walker walker,NpcPerformance.Action action,NpcPerformance.Mood mood,int rhythm){
  if(!walker.level().isClientSide&&!walker.isSleeping()&&!walker.isPassenger()&&!walker.isLawfullyRestrained())
   walker.setNpcPerformance(NpcPerformance.pack(NpcPerformance.code(action,mood,rhythm),walker.level().getGameTime()));
 }
 public static void part(Walker walker,NpcPerformance.Part part,NpcPerformance.Action action,NpcPerformance.Mood mood,int rhythm,int delay){
  if(!walker.level().isClientSide)
   walker.setNpcPerformancePart(part,NpcPerformance.pack(NpcPerformance.code(action,mood,rhythm),walker.level().getGameTime()+Math.clamp(delay,0,80)));
 }
}

package dev.realwalkers;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid="realwalkers")
final class FactionThresholdTitle {
 private record Visit(String inside,Vec3 position,int outsideTicks){}
 private static final Map<ServerPlayer,Visit> VISITS=new WeakHashMap<>();
 @SubscribeEvent static void walk(PlayerTickEvent.Post e){
  if(!(e.getEntity() instanceof ServerPlayer p)||p.tickCount%4!=0)return;
  if(p.serverLevel().dimension()!=Level.OVERWORLD||!p.isAlive()||p.isCreative()||p.isSpectator()){
   VISITS.remove(p);return;
  }
  var pos=p.position();var at=p.blockPosition();
  String owner=dev.realwalkers.territory.TerritoryHundredRuntime.claims(p.getServer()).stream()
      .filter(c->c.owns(at.getX()>>4,at.getZ()>>4)).map(c->c.id()).findFirst().orElse("");
  var prev=VISITS.get(p);
  if(prev!=null&&prev.position.distanceToSqr(pos)>36)prev=null;
  if(!owner.isEmpty()){
   if(prev==null||prev.inside.equals(owner)||prev.inside.isEmpty()){
    VISITS.put(p,new Visit(owner,pos,0));return;
   }
   // Adjacent claimed regions still have a real boundary between them.
  }else if(prev==null||prev.inside.isEmpty()){
   VISITS.put(p,new Visit("",pos,0));return;
  }
  if(prev==null)return;
  if(prev.outsideTicks<2){VISITS.put(p,new Visit(prev.inside,pos,prev.outsideTicks+1));return;}
  GodoneAbyss.firstNightExit(p);
  var key="GodoneFirstExit_"+prev.inside;
  if(!p.getPersistentData().getBoolean(key)){
   p.getPersistentData().putBoolean(key,true);
   AbyssVeilPacket.send(p,AbyssVeilPacket.TITLE);
  }
  VISITS.put(p,new Visit(owner,pos,0));
 }
 @SubscribeEvent static void logout(PlayerEvent.PlayerLoggedOutEvent e){VISITS.remove(e.getEntity());}
}

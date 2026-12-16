package dev.realwalkers;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Small offline lines triggered by the actual event, not scheduled combat narration. */
@EventBusSubscriber(modid="realwalkers")
public final class WalkerAmbientSpeech {
    private enum Beat {
        ROAD(360,54,0xead6ae,new String[]{"路宽，靠边走就好。","前面还有段路。","慢一点，别走散了。"}),
        WARNING(140,46,0xffd390,new String[]{"当心，有东西！","往后退，我看见怪了！","别散开，有动静！"}),
        STRIKE(110,34,0xffdfb9,new String[]{"喝！","来啊！","别想过去！","哈！"}),
        HURT(130,40,0xffb5a8,new String[]{"呃！","小心，它过来了！","退一步！"}),
        GATE(0,70,0xffe3af,new String[0]);
        final int delay,length,rgb;final String[] lines;
        Beat(int delay,int length,int rgb,String[] lines){this.delay=delay;this.length=length;this.rgb=rgb;this.lines=lines;}
    }
    private record Bubble(Display.TextDisplay entity,long until,Beat beat){}
    private static final Map<Walker,Bubble> active=new WeakHashMap<>();
    private static final Map<Walker,EnumMap<Beat,Long>> last=new WeakHashMap<>();
    private WalkerAmbientSpeech(){}
    static void gate(Walker actor,String text){talk(actor,Beat.GATE,text);}
    private static void talk(Walker actor,Beat beat){talk(actor,beat,null);}
    private static void talk(Walker actor,Beat beat,String supplied){
        if(!actor.isAlive()||actor.hasPose(net.minecraft.world.entity.Pose.SLEEPING)||actor.isUsingItem()||
            !(actor.level() instanceof ServerLevel l)||l.players().stream().noneMatch(p->p.distanceToSqr(actor)<361))return;
        long now=l.getGameTime();
        var stamp=last.computeIfAbsent(actor,k->new EnumMap<>(Beat.class));
        if(now-stamp.getOrDefault(beat,-2000L)<beat.delay)return;
        var previous=active.get(actor);
        if(previous!=null&&(beat!=Beat.GATE&&(previous.beat().ordinal()>=beat.ordinal()||beat==Beat.ROAD)))return;
        if(active.size()>=24&&previous==null)return;
        var bubble=EntityType.TEXT_DISPLAY.create(l);if(bubble==null)return;
        var n=new CompoundTag();
        String line=supplied==null?beat.lines[l.random.nextInt(beat.lines.length)]:supplied;
        if(beat==Beat.ROAD&&actor.social.temperament==Social.Temperament.RESERVED)line="走吧。";
        n.putString("text",Component.Serializer.toJson(Component.literal(line).withColor(beat.rgb),l.registryAccess()));
        n.putString("billboard","center");n.putString("alignment","center");n.putInt("background",0xe8251e19);
        n.putBoolean("shadow",true);n.putInt("line_width",132);n.putFloat("view_range",.37f);
        var light=new CompoundTag();light.putInt("block",15);light.putInt("sky",15);n.put("brightness",light);
        bubble.load(n);bubble.addTag("godone_ephemeral_camp_seat");follow(actor,bubble);
        if(!l.addFreshEntity(bubble))return;
        if(previous!=null)previous.entity().discard();
        active.put(actor,new Bubble(bubble,now+beat.length,beat));stamp.put(beat,now);
    }
    private static void follow(Walker actor,Display.TextDisplay bubble){
        bubble.setPos(actor.getX(),actor.getEyeY()+.42,actor.getZ());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void warning(LivingChangeTargetEvent e){
        if(e.getEntity() instanceof Enemy&&e.getNewAboutToBeSetTarget() instanceof Walker victim
           &&victim.hasLineOfSight(e.getEntity())&&!RoadPrayerWard.protects(victim))talk(victim,Beat.WARNING);
    }
    @SubscribeEvent
    public static void impact(LivingDamageEvent.Post e){
        if(e.getNewDamage()<=0)return;
        var other=e.getSource().getEntity();
        if(e.getEntity() instanceof Walker hurt&&other instanceof Mob&&!hurt.isAlliedTo(other))talk(hurt,Beat.HURT);
        if(other instanceof Walker walker&&e.getEntity() instanceof Enemy)talk(walker,Beat.STRIKE);
    }
    @SubscribeEvent
    public static void update(ServerTickEvent.Post e){
        var server=e.getServer();if(server.getTickCount()%4!=0)return;
        active.entrySet().removeIf(n->{
            var w=n.getKey();var b=n.getValue();
            if(!(w.level() instanceof ServerLevel l)||l.getServer()!=server)return false;
            if(!w.isAlive()||w.isRemoved()||w.hasPose(net.minecraft.world.entity.Pose.SLEEPING)||l.getGameTime()>b.until()){
                b.entity().discard();return true;
            }
            follow(w,b.entity());return false;
        });
        if(server.getTickCount()%100!=0)return;
        int announced=0;
        for(var p:server.getPlayerList().getPlayers()){
            if(p.isSpectator())continue;
            var nearby=p.serverLevel().getEntitiesOfClass(Walker.class,p.getBoundingBox().inflate(13,4,13),
                w->w.isAlive()&&!w.isPassenger()&&!FactionNightCamp.ownsMotion(w)&&w.getTarget()==null&&
                   dev.realwalkers.territory.FactionRoadPedestrians.ownsMotion(w)&&w.getDeltaMovement().horizontalDistance()>.035);
            for(var traveler:nearby)if(p.getRandom().nextInt(4)==0&&
                nearby.stream().anyMatch(companion->companion!=traveler&&companion.distanceToSqr(traveler)<24&&
                    NpcFieldAwareness.sameSquad(traveler.getPersistentData().getString("GodoneRoadSquad"),
                                               companion.getPersistentData().getString("GodoneRoadSquad")))){
                talk(traveler,Beat.ROAD);if(++announced>=3)return;
            }
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        active.entrySet().removeIf(n->{
            if(!(n.getKey().level() instanceof ServerLevel l)||l.getServer()!=e.getServer())return false;
            n.getValue().entity().discard();return true;
        });
        last.keySet().removeIf(w->w.level() instanceof ServerLevel l&&l.getServer()==e.getServer());
    }
}

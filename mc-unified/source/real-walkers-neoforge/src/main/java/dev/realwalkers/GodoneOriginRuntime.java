package dev.realwalkers;

import java.io.IOException;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@EventBusSubscriber(modid="realwalkers")
public final class GodoneOriginRuntime {
    private static final Map<MinecraftServer,Optional<GodoneOrigin.Choice>> WORLDS=new WeakHashMap<>();
    private static final String ORIGIN="GodoneWorldOrigin";
    private static final String DEAD="GodoneGodlessPerished";
    public static Optional<GodoneOrigin.Choice> choice(MinecraftServer s){
        return WORLDS.computeIfAbsent(s,server->{
            try{return GodoneOrigin.read(server.getWorldPath(LevelResource.ROOT));}
            catch(IOException e){org.slf4j.LoggerFactory.getLogger(GodoneOriginRuntime.class).error("Unable to read this world's origin",e);return Optional.empty();}
        });
    }
    @SubscribeEvent public static void start(ServerStartedEvent e){
        var s=e.getServer();
        choice(s).ifPresent(v->{
            if(v.hardcore()&&!s.isHardcore())throw new IllegalStateException("Godless origin requires a native Hardcore world");
            var m=DivineMeeting.get(s);boolean changed=false;
            for(var patron:GodoneOrigin.catalogue())if(!m.influence.active(patron.id()))changed|=m.influence.assess(patron.id(),0,0);
            if((v.kind()==GodoneOrigin.Kind.RISING||v.kind()==GodoneOrigin.Kind.WILD)&&!m.influence.active(v.god()))
                changed|=m.influence.assess(v.god(),0,0);
            if(changed){m.rankings.update(m.influence.scores(),m.influence::active);m.setDirty();}
        });
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent e){WORLDS.remove(e.getServer());}
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void login(PlayerEvent.PlayerLoggedInEvent e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p.getServer()==null)return;
        var data=p.getPersistentData();var persisted=data.getCompound("PlayerPersisted");
        choice(p.getServer()).ifPresent(c->{
            if(!persisted.contains(ORIGIN)){
                persisted.put(ORIGIN,c.tag());
                if(c.lineage()!=CharacterLineage.UNSET&&!persisted.contains("GodoneLineage"))persisted.putString("GodoneLineage",c.lineage().id());
                String settlement=GodoneOriginSpawn.settledFaction(p.getServer(),p.getUUID());
                if(c.kind()==GodoneOrigin.Kind.EXISTING){
                    persisted.putString("RealWalkersStartFaction",settlement.isEmpty()?"wanderer":settlement);
                    if(!settlement.isEmpty())persisted.putString("GodoneOriginRole","civilian");
                }else persisted.putString("RealWalkersStartFaction",c.faction());
                if(c.faithId().isEmpty()){persisted.remove("GodoneDeity");data.remove("GodoneDeity");}
                else{persisted.putString("GodoneDeity",c.faithId());data.putString("GodoneDeity",c.faithId());}
                data.put("PlayerPersisted",persisted);
            }
            if(c.hardcore()&&persisted.getBoolean(DEAD)&&!p.isSpectator())p.setGameMode(GameType.SPECTATOR);
        });
    }
    @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true)
    public static void death(LivingDeathEvent e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p.getServer()==null||
            !choice(p.getServer()).map(GodoneOrigin.Choice::hardcore).orElse(false))return;
        var data=p.getPersistentData();CompoundTag n=data.getCompound("PlayerPersisted");
        n.putBoolean(DEAD,true);data.put("PlayerPersisted",n);
        // The native Hardcore death handler, not a mod resurrection, owns this path.
        if(e.isCanceled())e.setCanceled(false);
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p.getServer()==null||e.isEndConquered())return;
        if(choice(p.getServer()).map(GodoneOrigin.Choice::hardcore).orElse(false)
            && p.getPersistentData().getCompound("PlayerPersisted").getBoolean(DEAD))p.setGameMode(GameType.SPECTATOR);
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){
        if(!e.isWasDeath()||!(e.getEntity() instanceof ServerPlayer p)||p.getServer()==null||
            !choice(p.getServer()).map(GodoneOrigin.Choice::hardcore).orElse(false))return;
        var data=p.getPersistentData();var n=data.getCompound("PlayerPersisted");
        n.putBoolean(DEAD,true);data.put("PlayerPersisted",n);p.setGameMode(GameType.SPECTATOR);
    }
}

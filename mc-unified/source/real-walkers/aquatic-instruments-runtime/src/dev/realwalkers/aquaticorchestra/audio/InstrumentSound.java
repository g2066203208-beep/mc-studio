package dev.realwalkers.aquaticorchestra.audio;

import com.mojang.logging.LogUtils;
import dev.realwalkers.aquaticorchestra.ApprovedItems;
import dev.realwalkers.aquaticorchestra.InstrumentItem;
import dev.realwalkers.aquaticorchestra.AquaticOrchestra;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class InstrumentSound {
    private static final int MAX_VOICES=8;
    private static final double START2=15*15, KEEP2=18*18;
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.soundTrace");
    private static final Map<UUID,Voice> VOICES=new HashMap<>();
    private static ClientLevel level;
    private InstrumentSound() {}

    private static String soundKey(ItemStack stack, Player player) {
        if(stack.isEmpty()||!InstrumentItem.isPlaying(stack,player))return null;
        var name=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if(name.getPath().equals("saxophone"))return null;
        return AquaticOrchestra.ID.equals(name.getNamespace())&&ApprovedItems.ALL.contains(name.getPath())?name.getPath():null;
    }
    private static String soundKey(Player player) {
        if(!player.isAlive()||player.isRemoved()||player.isSpectator())return null;
        String primary=soundKey(player.getMainHandItem(),player);
        return primary==null?soundKey(player.getOffhandItem(),player):primary;
    }
    @SubscribeEvent
    public static void step(ClientTickEvent.Post event) {
        Minecraft mc=Minecraft.getInstance();
        if(level!=mc.level) {
            for(Voice v:VOICES.values())mc.getSoundManager().stop(v);
            VOICES.clear();level=mc.level;
        }
        if(level==null||mc.player==null||mc.isPaused())return;
        if(mc.options.getSoundSourceVolume(SoundSource.MASTER)<=0
            ||mc.options.getSoundSourceVolume(SoundSource.PLAYERS)<=0){
            for(Voice v:VOICES.values())mc.getSoundManager().stop(v);
            VOICES.clear();return;
        }
        var live=new HashSet<UUID>();
        var candidates=level.players().stream()
            .filter(p->p.distanceToSqr(mc.player)<=(VOICES.containsKey(p.getUUID())?KEEP2:START2))
            .filter(p->soundKey(p)!=null)
            .sorted(Comparator.comparingDouble(p->p.distanceToSqr(mc.player)))
            .limit(MAX_VOICES).toList();
        for(var p:candidates)live.add(p.getUUID());
        VOICES.entrySet().removeIf(entry->{
            Voice voice=entry.getValue();
            boolean active=level.getGameTime()-voice.born<25||mc.getSoundManager().isActive(voice);
            if(active&&live.contains(entry.getKey())&&!voice.isStopped()&&voice.key.equals(soundKey(voice.actor)))return false;
            mc.getSoundManager().stop(voice);
            if(TRACE)LogUtils.getLogger().info("AQUA_SOUND stop {}",voice.key);
            return true;
        });
        for(var p:candidates)if(!VOICES.containsKey(p.getUUID())){
            String key=soundKey(p);var voice=new Voice(p,key);
            if(mc.getSoundManager().getSoundEvent(voice.getLocation())==null)continue;
            VOICES.put(p.getUUID(),voice);
            mc.getSoundManager().play(voice);
            if(TRACE)LogUtils.getLogger().info("AQUA_SOUND start {} player={} pos=({}, {}, {})",key,p.getScoreboardName(),voice.getX(),voice.getY(),voice.getZ());
        }
    }
    private static final class Voice extends AbstractTickableSoundInstance {
        final Player actor;final String key;
        final double originX,originZ;
        final long born;
        boolean moved;
        Voice(Player actor,String key) {
            super(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(
                AquaticOrchestra.ID,"performance."+key)),SoundSource.PLAYERS,RandomSource.create());
            this.actor=actor;this.key=key;this.born=actor.level().getGameTime();
            this.looping=true;this.delay=0;this.relative=false;
            this.attenuation=SoundInstance.Attenuation.LINEAR;this.pitch=1f;this.volume=.62f;
            originX=actor.getX();originZ=actor.getZ();position();
        }
        void position(){
            this.x=actor.getX();this.y=actor.getY()+1.15;this.z=actor.getZ();
        }
        @Override public void tick(){
            if(!key.equals(soundKey(actor))){stop();return;}
            position();
            if(TRACE&&!moved&&Math.hypot(x-originX,z-originZ)>1){
                moved=true;
                LogUtils.getLogger().info("AQUA_SOUND followed {} player={} pos=({}, {}, {}) active={}",key,actor.getScoreboardName(),x,y,z,Minecraft.getInstance().getSoundManager().isActive(this));
            }
        }
    }
}

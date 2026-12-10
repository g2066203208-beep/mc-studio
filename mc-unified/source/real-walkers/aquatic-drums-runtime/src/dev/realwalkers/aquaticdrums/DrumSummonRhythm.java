package dev.realwalkers.aquaticdrums;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.HitResult;

final class DrumSummonRhythm {
    private static final int MAX_PAUSE=12, MIN_PAUSE=2;
    private static final Map<UUID,Counter> COUNTERS=new HashMap<>();
    private DrumSummonRhythm(){}
    static final class Counter {
        long previous=Long.MIN_VALUE;
        int taps;
        int tap(long tick){
            if(taps>0&&tick-previous<MIN_PAUSE)return -1;
            if(taps>0&&tick-previous>MAX_PAUSE)taps=0;
            previous=tick;
            int count=++taps;
            if(count==4)taps=0;
            return count;
        }
    }
    static void reset(UUID id){COUNTERS.remove(id);}
    static void handle(ServerPlayer p,DrumInput.Hand input){
        if(input.channel()<0||input.channel()>2||p.isSpectator())return;
        if(input.action()==6){reset(p.getUUID());return;}
        if(input.action()==1||input.action()==3)reset(p.getUUID());
        if(input.action()!=4){DrumKitController.input(p,input);return;}
        if(input.channel()==2||!p.isAlive()||!p.getMainHandItem().is(AquaticDrums.STICK.get()))return;
        // Within the original stage, a human can always perform clacks without moving their kit.
        if(!DrumKitController.canCountInHere(p)){
            reset(p.getUUID());DrumKitController.input(p,input);return;
        }
        if(p.pick(3.5,0,false).getType()!=HitResult.Type.MISS){reset(p.getUUID());return;}
        long clock=p.serverLevel().getGameTime();
        int count=COUNTERS.computeIfAbsent(p.getUUID(),id->new Counter()).tap(clock);
        if(count<0)return;
        p.serverLevel().playSound(null,p.getX(),p.getY(),p.getZ(),AquaticDrums.sound("stick_clack"),
            SoundSource.PLAYERS,.75f,1.0f);
        p.displayClientMessage(Component.translatable("message.aquaticdrums.count_in",count),true);
        if(Boolean.getBoolean("aquaticdrums.trace"))
            com.mojang.logging.LogUtils.getLogger().info("DRUM_QA count_in tap={} tick={}",count,clock);
        if(count==4){reset(p.getUUID());DrumKitController.relocate(p);}
    }
}

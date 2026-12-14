package dev.realwalkers.encounter;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

/** No persistent tags or item tricks: draw/query the same active server roster that drives the escort. */
@EventBusSubscriber(modid="realwalkers")
public final class PrisonerEscortInteraction {
    private static final DustParticleOptions ROPE=new DustParticleOptions(new Vector3f(.47f,.27f,.11f), .44f);
    private static final DustParticleOptions WRIST=new DustParticleOptions(new Vector3f(.61f,.39f,.17f), .55f);
    private PrisonerEscortInteraction() {}

    @SubscribeEvent public static void exact(EntityInteractSpecific e){
        if(e.getEntity() instanceof ServerPlayer player && release(player,e.getTarget(),e.getHand())){
            e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
        }
    }
    @SubscribeEvent public static void fallback(EntityInteract e){
        if(e.getEntity() instanceof ServerPlayer player && release(player,e.getTarget(),e.getHand())){
            e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);
        }
    }

    private static boolean release(ServerPlayer player, Entity target, InteractionHand hand) {
        if(!Boolean.getBoolean("godone.prisonerEscort") || !(target instanceof PathfinderMob captive)
            || target.level()!=player.level() || !PrisonerEscort.isCaptive(player.serverLevel(),target.getUUID())
            || !PrisonerRescuePolicy.allowed(player.isAlive(),player.isSpectator(),player.isShiftKeyDown(),
                    player.getItemInHand(hand).isEmpty(),hand==InteractionHand.MAIN_HAND,
                    player.hasLineOfSight(captive),player.distanceToSqr(captive)))return false;
        if(!PrisonerEscort.rescue(player.serverLevel(), captive.getUUID()))return false;
        player.serverLevel().playSound(null,captive.blockPosition(),SoundEvents.LEASH_KNOT_BREAK,SoundSource.NEUTRAL,.50f,.90f);
        player.displayClientMessage(Component.literal("Captive freed."),true);
        return true;
    }

    @SubscribeEvent public static void visualTick(ServerTickEvent.Post e){
        if(!Boolean.getBoolean("godone.prisonerEscort") || e.getServer().getTickCount()%4!=0)return;
        for(var level:e.getServer().getAllLevels())PrisonerEscort.drawActive(level);
    }

    static void draw(ServerLevel level, PathfinderMob predecessor, PathfinderMob captive, boolean firstLink) {
        if(level.players().stream().noneMatch(p->p.distanceToSqr(captive)<36*36))return;
        Vec3 front=Vec3.directionFromRotation(0,captive.yBodyRot);
        Vec3 across=new Vec3(-front.z,0,front.x);
        Vec3 hands=captive.position().add(0,captive.getBbHeight()*.56,0).add(front.scale(.26));
        // Two small tie cues about a half-forearm apart. Ordinary limb animation is untouched.
        for(int i=-1;i<=1;i+=2) {
            Vec3 wrist=hands.add(across.scale(i*.10));
            dust(level,WRIST,wrist);
            dust(level,WRIST,wrist.add(0,.065,0));
            dust(level,WRIST,wrist.add(front.scale(-.055)));
        }
        if(predecessor==null)return;
        Vec3 pf=Vec3.directionFromRotation(0,predecessor.yBodyRot);
        Vec3 start=predecessor.position().add(0,predecessor.getBbHeight()*.56,0)
                .add(firstLink?new Vec3(-pf.z,0,pf.x).scale(.29).add(pf.scale(.12)):pf.scale(.26));
        double length=start.distanceTo(hands);
        int pieces=PrisonerRescuePolicy.visualPointBudget(length);
        for(int i=1;i<pieces;i++){
            double t=(double)i/pieces;
            dust(level,ROPE,start.lerp(hands,t).add(0,-.18*4*t*(1-t),0));
        }
    }

    private static void dust(ServerLevel level,DustParticleOptions kind,Vec3 p){
        level.sendParticles(kind,p.x,p.y,p.z,1,0,0,0,0);
    }
}

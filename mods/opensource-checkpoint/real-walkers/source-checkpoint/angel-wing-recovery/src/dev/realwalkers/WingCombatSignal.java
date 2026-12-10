package dev.realwalkers;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

/** Optional native signals; vanilla swing remains available without add-ons. */
final class WingCombatSignal {
    private static final boolean BETTER=ModList.get().isLoaded("bettercombat");
    private static final boolean MOB=BETTER&&ModList.get().isLoaded("better_mob_combat_reimagined");
    private WingCombatSignal() {}
    static float strength(LivingEntity actor,float delta){
        float result=Math.max(actor.swinging?.65f:0,actor.getAttackAnim(delta));
        if(BETTER&&Better.localSwing(actor))result=Math.max(result,.88f);
        if(MOB){
            Entity source=actor instanceof WalkerPlayerView?actor.level().getEntity(actor.getId()):actor;
            if(Mob.swing(source))result=Math.max(result,.90f);
        }
        return result;
    }
    private static final class Better {
        static boolean localSwing(LivingEntity actor){
            var client=Minecraft.getInstance();
            return actor==client.player&&client instanceof net.bettercombat.api.MinecraftClient_BetterCombat combat
                && (combat.getUpswingTicks()>0||combat.isWeaponSwingInProgress());
        }
    }
    private static final class Mob {
        static boolean swing(Entity actor){
            return actor instanceof bmc_re.better_mob_combat.api.MobCombatState combat
                &&(combat.bmc$getPendingAttack()!=null||combat.bmc$getWindupTicks()>0);
        }
    }
}

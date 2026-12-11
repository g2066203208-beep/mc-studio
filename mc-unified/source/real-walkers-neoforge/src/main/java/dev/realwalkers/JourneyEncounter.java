package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Monster;

final class JourneyEncounter {
   private UUID target;
   private long nextScan;
   private Object previousNative;

   boolean tick(Walker var1, ServerLevel var2) {
      if (!var1.getMainHandItem().isEmpty() && !var2.players().isEmpty() && Duel.initialize()) {
         Monster var3 = this.target == null ? null : (var2.getEntity(this.target) instanceof Monster var4 ? var4 : null);
         if (this.target != null && (var3 == null || !var3.isAlive() || var1.distanceToSqr(var3) > 144.0)) {
            LogUtils.getLogger()
               .info(
                  "[Public Journey] ENCOUNTER END actor={} target={} reason={}",
                  new Object[]{var1.getUUID(), this.target, var3 != null && !var3.isAlive() ? "defeated" : "left range"}
               );
            this.target = null;
            this.previousNative = null;
            var1.setTarget(null);
            var1.getNavigation().stop();
            var1.journeyCombatVisual(false);
         }

         if (var3 == null || this.target == null) {
            if (var2.getGameTime() < this.nextScan) {
               return false;
            }

            this.nextScan = var2.getGameTime() + 12L;
            var3 = var2.getEntitiesOfClass(Monster.class, var1.getBoundingBox().inflate(5.5), var1x -> var1x.isAlive() && var1.hasLineOfSight(var1x))
               .stream()
               .min(Comparator.comparingDouble(var1::distanceToSqr))
               .orElse(null);
            if (var3 == null) {
               return false;
            }

            this.target = var3.getUUID();
            var1.setTarget(var3);
            if (var3.getTarget() == null) {
               var3.setTarget(var1);
            }

            var1.journeyCombatVisual(true);
            LogUtils.getLogger().info("[Public Journey] ENCOUNTER START actor={} target={} type={}", new Object[]{var1.getUUID(), this.target, var3.getType()});
         }

         this.previousNative = Duel.nativePending(var1, this.previousNative);
         boolean var6 = var1.aimForNativeAttack(var3);
         if (this.previousNative != null) {
            var1.getNavigation().stop();
            return true;
         } else {
            if (var6 && var1.hasLineOfSight(var3) && Duel.inRange(var1, var3) && Duel.canContact(var1, var3)) {
               var1.getNavigation().stop();
               Duel.requestAttack(var1, var3);
               this.previousNative = Duel.nativePending(var1, this.previousNative);
            } else if (var1.tickCount % 8 == 0) {
               var1.getNavigation().moveTo(var3, 0.92);
            }

            return true;
         }
      } else {
         return false;
      }
   }
}

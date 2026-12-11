package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

final class Greeting {
   private static final int SETTLE_TICKS = 14;
   private static final int REPLY_GAP = 6;
   private static final int EXIT_GAP = 6;
   private static final double MAX_DISTANCE_SQ = 20.25;
   private static final Logger LOG = LogUtils.getLogger();
   private final UUID first;
   private final UUID second;
   private final long start;
   private final Social.Plan plan;
   private final long replyAt;
   private final long doneAt;
   private final boolean autonomous;
   private boolean leadWaved;
   private boolean replyWaved;
   private boolean stopped;

   static String start(Walker var0, Walker var1) {
      if (!ModList.get().isLoaded("emotecraft")) {
         return "Emotecraft must be installed to start this greeting.";
      } else {
         return !begin(var0, var1, new Social.Plan(Social.Relation.WARM, SocialGesture.WAVE, SocialGesture.WAVE), false)
            ? "Select two different standing, nearby walkers with a clear view, neither fighting nor already greeting."
            : "Greeting started. Their previous movement plans stay in place.";
      }
   }

   static boolean begin(Walker var0, Walker var1, Social.Plan var2, boolean var3) {
      if (ModList.get().isLoaded("emotecraft") && canPair(var0, var1) && var2.relation() != Social.Relation.AVOID) {
         Greeting var4 = new Greeting(var0, var1, var2, var3);
         var0.social.nextEncounter = Math.max(var0.social.nextEncounter, var4.start + 940L);
         var1.social.nextEncounter = Math.max(var1.social.nextEncounter, var4.start + 940L);
         var0.beginGreeting(var4);
         var1.beginGreeting(var4);
         LOG.info(
            "[Real Walkers Greeting] START a={} b={} tick={} mode={} lead={} reply={}",
            new Object[]{var0.getUUID(), var1.getUUID(), var4.start, var3 ? "automatic" : "manual", var2.lead(), var2.reply()}
         );
         return true;
      } else {
         return false;
      }
   }

   private Greeting(Walker var1, Walker var2, Social.Plan var3, boolean var4) {
      this.first = var1.getUUID();
      this.second = var2.getUUID();
      this.start = var1.level().getGameTime();
      this.plan = var3;
      this.autonomous = var4;
      this.replyAt = (long)(14 + var3.lead().ticks + 6);
      this.doneAt = this.replyAt + (long)var3.reply().ticks + 6L;
   }

   static boolean canPair(Walker var0, Walker var1) {
      return var0 != var1
         && eligible(var0)
         && eligible(var1)
         && var0.level() == var1.level()
         && var0.distanceToSqr(var1) <= 20.25
         && var0.distanceToSqr(var1) > 0.5625
         && var0.hasLineOfSight(var1)
         && var1.hasLineOfSight(var0);
   }

   static boolean eligible(Walker var0) {
      return safe(var0) && !var0.greetingActive() && !var0.isDuelParticipant();
   }

   private static boolean safe(Walker var0) {
      return var0.isAlive() && var0.onGround() && !var0.isPassenger() && !var0.isInWater() && var0.getTarget() == null;
   }

   void tick(Walker var1, ServerLevel var2) {
      Walker var3 = var2.getEntity(this.first) instanceof Walker var4 ? var4 : null;
      Walker var9 = var2.getEntity(this.second) instanceof Walker var10 ? var10 : null;
      if (!this.stopped
         && var3 != null
         && var9 != null
         && safe(var3)
         && safe(var9)
         && !var3.isDuelParticipant()
         && !var9.isDuelParticipant()
         && (!this.autonomous || Social.plan(var3, var9).relation() != Social.Relation.AVOID)
         && !(var3.distanceToSqr(var9) > 20.25)
         && var3.hasLineOfSight(var9)) {
         face(var1, var1 == var3 ? var9 : var3);
         if (var1 == var3) {
            long var11 = var2.getGameTime();
            long var7 = var11 - this.start;
            if (var7 >= this.doneAt) {
               this.finish(var2, var3, var9, false);
            } else {
               if (!this.leadWaved && var7 >= 14L) {
                  this.leadWaved = true;
                  var3.setGesture(var11, this.plan.lead());
                  LOG.info("[Real Walkers Greeting] {} a={} emote={} tick={}", new Object[]{this.plan.lead(), this.first, this.plan.lead().id, var11});
               }

               if (var7 >= (long)(14 + this.plan.lead().ticks) && var3.greetingWaveAt() != 0L) {
                  var3.clearGesture();
               }

               if (!this.replyWaved && var7 >= this.replyAt) {
                  this.replyWaved = true;
                  var9.setGesture(var11, this.plan.reply());
                  LOG.info(
                     "[Real Walkers Greeting] REPLY b={} emote={} gesture={} tick={}",
                     new Object[]{this.second, this.plan.reply().id, this.plan.reply(), var11}
                  );
               }

               if (var7 >= this.replyAt + (long)this.plan.reply().ticks && var9.greetingWaveAt() != 0L) {
                  var9.clearGesture();
               }
            }
         }
      } else {
         this.finish(var2, var3, var9, true);
         var1.endGreeting();
      }
   }

   private static void face(Walker var0, LivingEntity var1) {
      double var2 = var1.getX() - var0.getX();
      double var4 = var1.getZ() - var0.getZ();
      float var6 = (float)(Mth.atan2(var4, var2) * (180.0 / Math.PI)) - 90.0F;
      float var7 = var0.getYRot() + Mth.clamp(Mth.wrapDegrees(var6 - var0.getYRot()), -18.0F, 18.0F);
      var0.setYRot(var7);
      var0.setYHeadRot(var7);
      var0.setYBodyRot(var7);
   }

   private void finish(ServerLevel var1, Walker var2, Walker var3, boolean var4) {
      if (!this.stopped) {
         this.stopped = true;
         if (var2 != null) {
            var2.endGreeting();
         }

         if (var3 != null) {
            var3.endGreeting();
         }

         LOG.info("[Real Walkers Greeting] {} a={} b={} tick={}", new Object[]{var4 ? "INTERRUPTED" : "RESUMED", this.first, this.second, var1.getGameTime()});
      }
   }
}

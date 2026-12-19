package dev.realwalkers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Walker extends PathfinderMob {
   static final int MAX_POINTS = 32;
   static final int MAX_STEP = 24;
   private Walker.Mode mode = Walker.Mode.IDLE;
   private final List<BlockPos> route = new ArrayList<>();
   private int nextPoint;
   private BlockPos low;
   private BlockPos high;
   private int waitTicks;
   private long nextRetry;
   private BlockPos target;
   private Commute commute;
   private Journey journey;
   private final JourneyEncounter journeyEncounter = new JourneyEncounter();
   private static final EntityDataAccessor<Long> GREET_WAVE_AT = SynchedEntityData.defineId(Walker.class, EntityDataSerializers.LONG);
   private static final EntityDataAccessor<Integer> GREET_GESTURE = SynchedEntityData.defineId(Walker.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Long> NPC_PERFORMANCE = SynchedEntityData.defineId(Walker.class, EntityDataSerializers.LONG);
   private Greeting greeting;
   final Social social = new Social();
   private static final EntityDataAccessor<Integer> ANGEL_WINGS = SynchedEntityData.defineId(Walker.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> UNDEAD_STAGE = SynchedEntityData.defineId(Walker.class, EntityDataSerializers.INT);
   private int characterRank = 1;
   private static final EntityDataAccessor<String> NPC_SKIN_KEY = SynchedEntityData.defineId(Walker.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Boolean> LAWFULLY_RESTRAINED = SynchedEntityData.defineId(Walker.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> DUEL_VISUAL = SynchedEntityData.defineId(Walker.class, EntityDataSerializers.BOOLEAN);
   private static final java.util.List<EntityDataAccessor<Long>> NPC_PARTS =
       java.util.stream.IntStream.range(0,NpcPerformance.Part.values().length)
         .mapToObj(i->SynchedEntityData.defineId(Walker.class,EntityDataSerializers.LONG)).toList();
   private static final EntityDataAccessor<String> LINEAGE = SynchedEntityData.defineId(Walker.class, EntityDataSerializers.STRING);
   private UUID duelOpponent;
   private long duelAt;
   private Object oldNativeAttack;
   private BlockPos duelOrigin;
   private int duelRepath;
   private long duelRetreatUntil;
   private boolean duelStepActive;

   void journeyCombatVisual(boolean var1) {
      this.entityData.set(DUEL_VISUAL, var1);
   }

   void startJourney(List<BlockPos> var1) {
      this.journey = new Journey(var1);
      this.restartMotion();
   }

   public void assignSocial(String var1, String var2) {
      boolean var3 = "angel".equals(this.social.faction);
      this.social.assign(var1, var2);
      FactionPopulation.membershipChanged(this);
      if (!var3 && "angel".equals(this.social.faction) && this.characterRank == 1) {
         this.characterRank = 2;
      }

      this.refreshSpecies();
      this.social.nextEncounter = this.level().getGameTime() + 120L;
   }

   int characterRank() {
      return this.characterRank;
   }

   int undeadStage() {
      return (Integer)this.entityData.get(UNDEAD_STAGE);
   }

   boolean isZombieAppearance() {
      return this.undeadStage() != 0;
   }

   private void refreshSpecies() {
      this.refreshAngelWings();
      boolean var1 = "undead".equals(this.social.faction) || "zombie".equals(this.social.faction);
      this.entityData.set(UNDEAD_STAGE, var1 ? Math.min(6, this.characterRank) : 0);
   }

   int angelWings() {
      return (Integer)this.entityData.get(ANGEL_WINGS);
   }

   boolean setAngelRank(int var1) {
      return "angel".equals(this.social.faction) && this.setCharacterRank(var1);
   }

   boolean setCharacterRank(int var1) {
      if (var1 != CharacterProgression.clamp(var1)) {
         return false;
      } else {
         this.characterRank = var1;
         this.refreshSpecies();
         return true;
      }
   }

   private void refreshAngelWings() {
      this.entityData.set(ANGEL_WINGS, "angel".equals(this.social.faction) ? this.characterRank : 0);
   }

   protected void defineSynchedData(Builder var1) {
      super.defineSynchedData(var1);
      var1.define(GREET_WAVE_AT, 0L);
      var1.define(GREET_GESTURE, 0);
      var1.define(NPC_PERFORMANCE, 0L);
      var1.define(DUEL_VISUAL, false);
      var1.define(LAWFULLY_RESTRAINED, false);
      var1.define(NPC_SKIN_KEY, "");
      var1.define(LINEAGE, "");
      var1.define(ANGEL_WINGS, 0);
      var1.define(UNDEAD_STAGE, 0);
      for(var key:NPC_PARTS)var1.define(key,0L);
   }

   public CharacterLineage lineage() {
      return CharacterLineage.byId(this.entityData.get(LINEAGE));
   }

   public void setLineage(CharacterLineage lineage) {
      if (!this.level().isClientSide) {
         this.entityData.set(LINEAGE,lineage.id());
         CharacterLineageAccess.applyScale(this,lineage);
      }
   }

   public boolean isLawfullyRestrained() {
      return this.entityData.get(LAWFULLY_RESTRAINED);
   }

   public void setLawfullyRestrained(boolean value) {
      if (!this.level().isClientSide) this.entityData.set(LAWFULLY_RESTRAINED, value);
   }

   @Override public void startUsingItem(net.minecraft.world.InteractionHand hand) {
      if (!this.isLawfullyRestrained()) super.startUsingItem(hand);
   }

   public long npcPerformance() {return this.entityData.get(NPC_PERFORMANCE);}

   public void setNpcPerformance(long packed) {this.entityData.set(NPC_PERFORMANCE, packed);}

   public long npcPerformancePart(NpcPerformance.Part part){return this.entityData.get(NPC_PARTS.get(part.ordinal()));}

   public void setNpcPerformancePart(NpcPerformance.Part part,long packed){this.entityData.set(NPC_PARTS.get(part.ordinal()),packed);}

   public boolean nativePerformanceHandsBusy() {return this.greetingGesture()!=SocialGesture.NONE||this.duelOpponent!=null||this.entityData.get(DUEL_VISUAL);}

   long greetingWaveAt() {
      return (Long)this.entityData.get(GREET_WAVE_AT);
   }

   SocialGesture greetingGesture() {
      return SocialGesture.byCode((Integer)this.entityData.get(GREET_GESTURE));
   }

   void setGesture(long var1, SocialGesture var3) {
      this.entityData.set(GREET_GESTURE, var3.ordinal());
      this.entityData.set(GREET_WAVE_AT, var1);
   }

   void clearGesture() {
      this.setGesture(0L, SocialGesture.NONE);
   }

   void beginGreeting(Greeting var1) {
      this.greeting = var1;
      this.restartMotion();
   }

   void endGreeting() {
      this.greeting = null;
      this.clearGesture();
      this.restartMotion();
   }

   boolean greetingActive() {
      return this.greeting != null;
   }

   public String assignedSkinKey() { return this.entityData.get(NPC_SKIN_KEY); }

   /** Synchronize the same persistent catalog skin before a vehicle takes over the AI tick. */
   public boolean ensureCatalogSkin() {
      if (!this.assignedSkinKey().isEmpty()) return true;
      if (!(this.level() instanceof ServerLevel level) || this.getTags().contains("godone_armor_witness")) return false;
      String skin = dev.realwalkers.skins.NpcSkinReservations.assign(level, this.getUUID());
      if (skin.isEmpty()) return false;
      this.entityData.set(NPC_SKIN_KEY, skin);
      return true;
   }


   boolean isDuelVisual() {
      return (Boolean)this.entityData.get(DUEL_VISUAL);
   }

   boolean isDuelParticipant() {
      return this.duelOpponent != null;
   }

   boolean isDuelWith(UUID var1) {
      return this.duelOpponent != null && this.duelOpponent.equals(var1) && this.level().getGameTime() >= this.duelAt;
   }

   void prepareDuel(UUID var1, long var2) {
      this.duelOpponent = var1;
      this.duelAt = var2 + 140L;
      this.duelOrigin = this.blockPosition();
   }

   void finishDuel() {
      this.duelOpponent = null;
      this.entityData.set(DUEL_VISUAL, false);
      this.oldNativeAttack = null;
      this.clearDuelStep();
      this.setTarget(null);
      this.restartMotion();
   }

   private void fight() {
      if (!(this.level() instanceof ServerLevel var1) || var1.getGameTime() < this.duelAt) {
         return;
      }

      if (var1.getGameTime() - this.duelAt <= 3600L
         && this.blockPosition().closerThan(this.duelOrigin, 20.0)
         && var1.getEntity(this.duelOpponent) instanceof Walker var3
         && var3.isAlive()
         && var3.isDuelWith(this.getUUID())) {
         this.entityData.set(DUEL_VISUAL, true);
         if (this.getTarget() != var3) {
            this.setTarget(var3);
         }

         this.oldNativeAttack = Duel.nativePending(this, this.oldNativeAttack);
         this.getLookControl().setLookAt(var3, 45.0F, 40.0F);
         if (this.oldNativeAttack != null) {
            this.getNavigation().stop();
            boolean var17 = this.aimForNativeAttack(var3);
            if (!var17 || !Duel.windingUp(this) || Duel.canContact(this, var3) || !this.getSensing().hasLineOfSight(var3) || !this.shortDuelStep(var3, 1.0)) {
               this.clearDuelStep();
            }

            return;
         }

         this.clearDuelStep();
         double var4 = (double)this.distanceTo(var3);
         long var6 = var1.getGameTime();
         if (var6 < this.duelRetreatUntil && !this.getNavigation().isDone() && var4 < 1.85) {
            return;
         }

         if (var4 < (Duel.usesRapier(this) ? 0.65 : 1.3) && var6 >= this.duelRetreatUntil) {
            Vec3 var8 = this.position().subtract(var3.position()).multiply(1.0, 0.0, 1.0).normalize();
            if (var8.lengthSqr() > 0.5) {
               for (int var12 : new int[]{0, 1, -1}) {
                  Vec3 var13 = this.position().add(var8.scale(1.55)).add(-var8.z * (double)var12, 0.0, var8.x * (double)var12);
                  BlockPos var14 = BlockPos.containing(var13);
                  if (var14.closerThan(this.duelOrigin, 14.0) && this.standable(var14)) {
                     Path var15 = this.getNavigation().createPath(var14, 0);
                     if (var15 != null && var15.canReach() && this.getNavigation().moveTo(var15, 0.88)) {
                        this.duelRetreatUntil = var6 + 12L;
                        return;
                     }
                  }
               }
            }
         }

         boolean var18 = this.getSensing().hasLineOfSight(var3);
         boolean var19 = Duel.usesRapier(this);
         boolean var20 = var18 && Duel.inRange(this, var3);
         if (var20) {
            this.getNavigation().stop();
            if (!this.aimForNativeAttack(var3)) {
               return;
            }

            if (Duel.canContact(this, var3)) {
               Duel.requestAttack(this, var3);
               this.oldNativeAttack = Duel.nativePending(this, this.oldNativeAttack);
               return;
            }

            if (!Duel.usesRapier(this) || !this.shortDuelStep(var3, 1.0)) {
               this.getNavigation().moveTo(var3, 0.88);
            }

            return;
         }

         if (var19 && var18 && var4 < 2.65 && this.shortDuelStep(var3, 1.0)) {
            this.getNavigation().stop();
            return;
         }

         if (++this.duelRepath % 5 == 1 || this.getNavigation().isDone()) {
            this.getNavigation().moveTo(var3, 0.93);
         }

         return;
      }

      this.finishDuel();
   }

   private boolean shortDuelStep(Walker var1, double var2) {
      Vec3 var4 = var1.position().subtract(this.position());
      if (this.onGround() && !(Math.abs(var4.y) > 0.4)) {
         Vec3 var5 = new Vec3(var4.x, 0.0, var4.z);
         double var6 = var5.horizontalDistance();
         double var8 = Math.min(0.65, var6 - 0.68);
         if (var8 < 0.06) {
            return false;
         } else {
            Vec3 var10 = var5.scale(var8 / var6);
            if (!this.safeDuelStep(var10) && !this.safeDuelStep(var10 = var10.yRot(0.45F)) && !this.safeDuelStep(var10 = var10.yRot(-0.9F))) {
               return false;
            } else {
               if (Boolean.getBoolean("realwalkers.traceDuel") && this.tickCount % 20 == 0) {
                  System.out
                     .println(
                        "[Real Walkers Duel] approach name="
                           + this.getName().getString()
                           + " gap="
                           + var6
                           + " floor="
                           + this.blockPosition()
                           + " delay="
                           + Duel.windingUp(this)
                     );
               }

               this.getMoveControl().setWantedPosition(this.getX() + var10.x, this.getY(), this.getZ() + var10.z, var2 * 0.88);
               this.duelStepActive = true;
               return true;
            }
         }
      } else {
         return false;
      }
   }

   private boolean safeDuelStep(Vec3 var1) {
      for (double var5 : new double[]{0.5, 1.0}) {
         Vec3 var7 = var1.scale(var5);
         BlockPos var8 = BlockPos.containing(this.position().add(var7));
         AABB var9 = this.getBoundingBox().move(var7);
         if (!var8.closerThan(this.duelOrigin, 14.0)
            || !this.standable(var8)
            || !this.level().noCollision(this, var9)
            || this.level().noCollision(this, var9.move(0.0, -0.18, 0.0))) {
            return false;
         }
      }

      return true;
   }

   private void clearDuelStep() {
      if (this.duelStepActive) {
         this.getMoveControl().setWantedPosition(this.getX(), this.getY(), this.getZ(), 0.0);
         this.duelStepActive = false;
      }
   }

   boolean aimForNativeAttack(LivingEntity var1) {
      double var2 = var1.getX() - this.getX();
      double var4 = var1.getZ() - this.getZ();
      if (var2 * var2 + var4 * var4 < 0.001) {
         return false;
      } else {
         float var6 = (float)(Mth.atan2(var4, var2) * (180.0 / Math.PI)) - 90.0F;
         float var7 = Mth.wrapDegrees(var6 - this.getYRot());
         float var8 = this.getYRot() + Mth.clamp(var7, -28.0F, 28.0F);
         this.setYRot(var8);
         this.setYBodyRot(var8);
         return Math.abs(Mth.wrapDegrees(var6 - var8)) <= 10.0F;
      }
   }

   public Walker(EntityType<? extends PathfinderMob> var1, Level var2) {
      super(var1, var2);
      this.setPersistenceRequired();
      this.setCanPickUpLoot(false);
   }

   boolean startCommute(String var1) {
      if (this.level() instanceof ServerLevel var2) {
         SettlementMap var5 = SettlementMap.get(var2);
         SettlementMap.Road var4 = var5.road(var1);
         if (var5.complete(var4) && var5.town(var4.a()).contains(this.chunkPosition())) {
            this.commute = new Commute(var1);
            this.mode = Walker.Mode.COMMUTE;
            this.restartMotion();
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   boolean commuteTarget(BlockPos var1, Set<ChunkPos> var2, boolean var3) {
      if ((!var3 || !(this.distanceToSqr((double)var1.getX() + 0.5, (double)var1.getY(), (double)var1.getZ() + 0.5) < 9.0)) && this.standable(var1)) {
         PathNavigation var4 = this.getNavigation();
         Path var5 = var4.createPath(var1, 0);
         if (var5 != null && var5.canReach()) {
            for (int var6 = 0; var6 < var5.getNodeCount(); var6++) {
               ChunkPos var7 = new ChunkPos(var5.getNodePos(var6));
               if (!var2.contains(var7) || !this.level().hasChunk(var7.x, var7.z)) {
                  return false;
               }
            }

            return var4.moveTo(var5, 0.93);
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   boolean addWaypoint(BlockPos var1) {
      if (this.route.size() >= 32) {
         return false;
      } else {
         BlockPos var2 = this.route.isEmpty() ? this.blockPosition() : this.route.getLast();
         if (this.admissible(var1)
            && sameLeg(var2, var1)
            && (this.route.isEmpty() || sameLeg(this.route.getFirst(), var1))
            && (this.route.isEmpty() || !var2.equals(var1))) {
            this.route.add(var1.immutable());
            if (this.route.size() >= 2) {
               this.mode = Walker.Mode.ROUTE;
               if (this.route.size() == 2) {
                  this.nextPoint = 0;
               }
            } else {
               this.mode = Walker.Mode.IDLE;
            }

            this.restartMotion();
            return true;
         } else {
            return false;
         }
      }
   }

   private static boolean sameLeg(BlockPos var0, BlockPos var1) {
      return var0.distSqr(var1) <= 576.0;
   }

   private boolean admissible(BlockPos var1) {
      return var1.getY() >= this.level().getMinBuildHeight()
         && var1.getY() < this.level().getMaxBuildHeight()
         && this.level().getWorldBorder().isWithinBounds(var1)
         && this.level().hasChunkAt(var1);
   }

   boolean setArea(BlockPos var1, BlockPos var2) {
      BlockPos var3 = min(var1, var2);
      BlockPos var4 = max(var1, var2);
      if (validSpan(var3, var4) && this.admissible(var3) && this.admissible(var4) && inside(this.blockPosition(), var3, var4)) {
         this.low = var3.immutable();
         this.high = var4.immutable();
         this.mode = Walker.Mode.AREA;
         this.restartMotion();
         return true;
      } else {
         return false;
      }
   }

   void stopWalking() {
      this.mode = Walker.Mode.IDLE;
      this.restartMotion();
   }

   void resetRoute() {
      this.route.clear();
      this.nextPoint = 0;
      if (this.mode == Walker.Mode.ROUTE) {
         this.stopWalking();
      }
   }

   private static boolean validSpan(BlockPos var0, BlockPos var1) {
      long var2 = (long)var1.getX() - (long)var0.getX();
      long var4 = (long)var1.getY() - (long)var0.getY();
      long var6 = (long)var1.getZ() - (long)var0.getZ();
      return var2 >= 0L && var2 < 24L && var4 >= 0L && var4 < 9L && var6 >= 0L && var6 < 24L && (var2 >= 1L || var6 >= 1L);
   }

   private static BlockPos min(BlockPos var0, BlockPos var1) {
      return new BlockPos(Math.min(var0.getX(), var1.getX()), Math.min(var0.getY(), var1.getY()), Math.min(var0.getZ(), var1.getZ()));
   }

   private static BlockPos max(BlockPos var0, BlockPos var1) {
      return new BlockPos(Math.max(var0.getX(), var1.getX()), Math.max(var0.getY(), var1.getY()), Math.max(var0.getZ(), var1.getZ()));
   }

   private static boolean inside(BlockPos var0, BlockPos var1, BlockPos var2) {
      return var0.getX() >= var1.getX()
         && var0.getX() <= var2.getX()
         && var0.getY() >= var1.getY()
         && var0.getY() <= var2.getY()
         && var0.getZ() >= var1.getZ()
         && var0.getZ() <= var2.getZ();
   }

   private void restartMotion() {
      this.getNavigation().stop();
      this.target = null;
      this.waitTicks = 0;
      this.nextRetry = 0L;
   }

   String describe() {
      if (this.mode == Walker.Mode.COMMUTE && this.commute != null) {
         return "commute | " + this.commute.status();
      } else {
         String var1 = this.mode.name().toLowerCase(Locale.ROOT) + " | points " + this.route.size();
         if (this.mode == Walker.Mode.ROUTE) {
            var1 = var1 + " | next " + (this.nextPoint + 1);
         }

         if (this.mode == Walker.Mode.AREA) {
            var1 = var1 + " | " + this.low.toShortString() + " .. " + this.high.toShortString();
         }

         return var1;
      }
   }

   protected void customServerAiStep() {
      super.customServerAiStep();
      if (dev.realwalkers.encounter.GodoneRestraints.enforce(this)) {
         TownCivilLife.release(this);
         // Keep uncomplicated walking and escort movement, but no social/work/duel activity.
         if (this.duelOpponent != null) this.finishDuel();
         if (this.level() instanceof ServerLevel escortLevel && dev.realwalkers.encounter.PrisonerEscort.isCaptive(escortLevel, this.getUUID())) return;
         if (this.onGround() && !this.isPassenger()) {
            if (this.waitTicks > 0) this.waitTicks--;
            else if (this.mode == Walker.Mode.ROUTE && this.route.size() >= 2) this.advanceRoute();
            else if (this.mode == Walker.Mode.AREA && this.low != null && this.high != null) this.advanceArea();
         }
         return;
      }
      if (this.level() instanceof ServerLevel escortLevel && dev.realwalkers.encounter.PrisonerEscort.isCaptive(escortLevel, this.getUUID())) return;
      if (CityGateGuards.ownsMotion(this) || CityGateInspection.yields(this)) {TownCivilLife.release(this);return;}
      if (CityPatrols.ownsMotion(this) || InnService.owns(this) || CityFoodWorkers.owns(this)) {TownCivilLife.release(this);return;}
      if (RoadTravelers.ownsMotion(this) || SpringVisitors.ownsMotion(this)) {TownCivilLife.release(this);return;} // the traffic scheduler owns this walker only
      if (this.tickCount % 120 == 0) this.ensureCatalogSkin();
      if (dev.realwalkers.territory.FactionRoadPedestrians.ownsMotion(this)
          || dev.realwalkers.territory.FactionRoadHandcart.ownsMotion(this)
          || FactionNightCamp.ownsMotion(this)
          || dev.realwalkers.territory.NpcPhysicalShopping.ownsMotion(this)
          || dev.realwalkers.territory.NpcShelfRestock.ownsMotion(this)
          || dev.realwalkers.territory.TownResidentDay.ownsMotion(this)) {TownCivilLife.release(this);return;}
      if (this.level() instanceof ServerLevel var1 && Battle.step(this, var1)) {
         TownCivilLife.release(this);
         return;
      }

      if (CitySafety.ownsMotion(this) || JusticePrecinct.owns(this)) { TownCivilLife.release(this); return; }
      if (NpcCrowd.owns(this)) { TownCivilLife.release(this); return; }
      if (this.journey == null && this.level() instanceof ServerLevel civic && TownCivilLife.step(this, civic)) return;

      if (this.duelOpponent != null) {
         this.fight();
      } else if (this.greeting != null && this.level() instanceof ServerLevel var6) {
         this.greeting.tick(this, var6);
      } else if (this.journey != null && this.level() instanceof ServerLevel var5) {
         if (!this.journey.done() && !this.journeyEncounter.tick(this, var5)) {
            this.journey.tick(this, var5);
         }
      } else {
         if (this.level() instanceof ServerLevel var3 && Social.step(this, var3)) {
            return;
         }

         if (this.mode != Walker.Mode.IDLE && !this.isPassenger() && (this.onGround() || this.isInWater())) {
            if (this.waitTicks > 0) {
               this.waitTicks--;
            } else {
               if (this.mode == Walker.Mode.COMMUTE && this.commute != null && this.level() instanceof ServerLevel var4) {
                  this.commute.tick(this, var4);
               } else if (this.mode == Walker.Mode.ROUTE && this.route.size() >= 2) {
                  this.advanceRoute();
               } else if (this.mode == Walker.Mode.AREA && this.low != null && this.high != null) {
                  this.advanceArea();
               }
            }
         }
      }
   }

   boolean reached(BlockPos var1) {
      double var2 = this.getX() - (double)var1.getX() - 0.5;
      double var4 = this.getZ() - (double)var1.getZ() - 0.5;
      return var2 * var2 + var4 * var4 < 0.42250000000000004 && Math.abs(this.getY() - (double)var1.getY()) < 1.15;
   }

   private void advanceRoute() {
      BlockPos var1 = this.route.get(this.nextPoint);
      if (this.reached(var1)) {
         this.nextPoint = (this.nextPoint + 1) % this.route.size();
         this.restartMotion();
         this.waitTicks = 8;
      } else if (this.getNavigation().isDone() && (long)this.tickCount >= this.nextRetry) {
         this.nextRetry = (long)(this.tickCount + 30);
         this.go(var1, false);
      }
   }

   private void advanceArea() {
      if (!inside(this.blockPosition(), this.low, this.high)) {
         this.getNavigation().stop();
         this.target = null;
      } else if (this.getNavigation().isDone() || this.target == null || this.reached(this.target)) {
         if (this.target != null) {
            this.target = null;
            this.getNavigation().stop();
            this.waitTicks = 30 + this.random.nextInt(36);
         } else if ((long)this.tickCount >= this.nextRetry) {
            this.nextRetry = (long)(this.tickCount + 18);
            int var1 = this.low.getX() + this.random.nextInt(this.high.getX() - this.low.getX() + 1);
            int var2 = this.low.getZ() + this.random.nextInt(this.high.getZ() - this.low.getZ() + 1);
            int var3 = Math.max(this.getBlockY() - this.low.getY(), this.high.getY() - this.getBlockY());

            for (int var4 = 0; var4 <= var3; var4++) {
               for (byte var5 = 1; var5 >= -1; var5 -= 2) {
                  BlockPos var6 = new BlockPos(var1, this.getBlockY() + var5 * var4, var2);
                  if (inside(var6, this.low, this.high) && !this.reached(var6) && this.standable(var6) && this.go(var6, true)) {
                     this.target = var6;
                     return;
                  }

                  if (var4 == 0) {
                     break;
                  }
               }
            }
         }
      }
   }

   private boolean standable(BlockPos var1) {
      return this.admissible(var1)
         && !this.level().getBlockState(var1.below()).getCollisionShape(this.level(), var1.below()).isEmpty()
         && this.level().getBlockState(var1).getCollisionShape(this.level(), var1).isEmpty()
         && this.level().getBlockState(var1.above()).getCollisionShape(this.level(), var1.above()).isEmpty()
         && this.level().getFluidState(var1).isEmpty();
   }

   private boolean go(BlockPos var1, boolean var2) {
      if (!this.admissible(var1)) {
         return false;
      } else {
         PathNavigation var3 = this.getNavigation();
         Path var4 = var3.createPath(var1, 0);
         if (var4 != null && var4.canReach()) {
            if (var2) {
               for (int var5 = 0; var5 < var4.getNodeCount(); var5++) {
                  if (!inside(var4.getNodePos(var5), this.low, this.high)) {
                     return false;
                  }
               }
            }

            return var3.moveTo(var4, 0.93);
         } else {
            return false;
         }
      }
   }

   public void addAdditionalSaveData(CompoundTag var1) {
      super.addAdditionalSaveData(var1);
      var1.put("WalkSocial", this.social.save());
      if (this.lineage() != CharacterLineage.UNSET) var1.putString("GodoneLineage", this.lineage().id());
      var1.putInt("CharacterRank", this.characterRank);
      var1.putString("WalkMode", this.mode.name());
      if (this.journey != null) {
         var1.put("PublicJourney", this.journey.save());
      }

      if (this.commute != null) {
         var1.put("WalkCommute", this.commute.save());
      }

      var1.putInt("WalkNextPoint", this.nextPoint);
      ListTag var2 = new ListTag();

      for (BlockPos var4 : this.route) {
         CompoundTag var5 = new CompoundTag();
         var5.putLong("Pos", var4.asLong());
         var2.add(var5);
      }

      var1.put("WalkPoints", var2);
      if (this.low != null && this.high != null) {
         var1.putLong("WalkAreaMin", this.low.asLong());
         var1.putLong("WalkAreaMax", this.high.asLong());
      }
   }

   public void readAdditionalSaveData(CompoundTag var1) {
      super.readAdditionalSaveData(var1);
      this.social.load(var1.getCompound("WalkSocial"));
      this.setLineage(CharacterLineage.byId(var1.getString("GodoneLineage")));
      boolean var2 = "angel".equals(this.social.faction);
      this.characterRank = var1.contains("CharacterRank", 3)
         ? CharacterProgression.clamp(var1.getInt("CharacterRank"))
         : (var2 && var1.contains("AngelRank", 3) ? CharacterProgression.clamp(var1.getInt("AngelRank")) : CharacterProgression.starting(var2));
      this.refreshSpecies();
      this.journey = Journey.load(var1.getCompound("PublicJourney"));
      this.setPersistenceRequired();
      this.route.clear();
      ListTag var3 = var1.getList("WalkPoints", 10);

      for (int var4 = 0; var4 < Math.min(var3.size(), 32); var4++) {
         if (var3.getCompound(var4).contains("Pos", 4)) {
            this.route.add(BlockPos.of(var3.getCompound(var4).getLong("Pos")));
         }
      }

      this.nextPoint = this.route.isEmpty() ? 0 : Math.floorMod(var1.getInt("WalkNextPoint"), this.route.size());
      this.low = this.high = null;
      if (var1.contains("WalkAreaMin", 4) && var1.contains("WalkAreaMax", 4)) {
         BlockPos var7 = BlockPos.of(var1.getLong("WalkAreaMin"));
         BlockPos var5 = BlockPos.of(var1.getLong("WalkAreaMax"));
         if (validSpan(var7, var5)) {
            this.low = var7;
            this.high = var5;
         }
      }

      try {
         this.mode = Walker.Mode.valueOf(var1.getString("WalkMode"));
      } catch (IllegalArgumentException var6) {
         this.mode = Walker.Mode.IDLE;
      }

      this.commute = Commute.load(var1.getCompound("WalkCommute"));
      if (this.mode == Walker.Mode.ROUTE && this.route.size() < 2
         || this.mode == Walker.Mode.AREA && this.low == null
         || this.mode == Walker.Mode.COMMUTE && this.commute == null) {
         this.mode = Walker.Mode.IDLE;
      }

      this.restartMotion();
   }

   private static enum Mode {
      IDLE,
      ROUTE,
      AREA,
      COMMUTE;
   }
}


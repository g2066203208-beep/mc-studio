package dev.realwalkers;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

final class Social {
   static final int AFFINITY_LIMIT = 24;
   String faction = "";
   Social.Temperament temperament = Social.Temperament.NEUTRAL;
   long nextEncounter;
   private final LinkedHashMap<UUID, Social.Affinity> preferences = new LinkedHashMap<>();

   static boolean validFaction(String var0) {
      return var0.matches("[a-z][a-z0-9_]{0,23}");
   }

   void assign(String var1, String var2) {
      this.faction = validFaction(var1) ? var1 : "";
      this.temperament = Social.Temperament.parse(var2);
   }

   void prefer(UUID var1, Social.Affinity var2) {
      if (var2 == Social.Affinity.DEFAULT) {
         this.preferences.remove(var1);
      } else {
         if (!this.preferences.containsKey(var1) && this.preferences.size() >= 24) {
            this.preferences.remove(this.preferences.keySet().iterator().next());
         }

         this.preferences.put(var1, var2);
      }
   }

   static Social.Plan plan(Walker var0, Walker var1) {
      Social var2 = var0.social;
      Social var3 = var1.social;
      Social.Affinity var4 = var2.preferences.getOrDefault(var1.getUUID(), Social.Affinity.DEFAULT);
      Social.Affinity var5 = var3.preferences.getOrDefault(var0.getUUID(), Social.Affinity.DEFAULT);
      boolean var6 = !var2.faction.isEmpty() && var2.faction.equals(var3.faction);
      Social.Relation var7 = var4 == Social.Affinity.AVOID || var5 == Social.Affinity.AVOID
         ? Social.Relation.AVOID
         : (
            var4 != Social.Affinity.FRIEND && var5 != Social.Affinity.FRIEND && !var6
               ? (var2.temperament != Social.Temperament.WARY && var3.temperament != Social.Temperament.WARY ? Social.Relation.NEUTRAL : Social.Relation.AVOID)
               : Social.Relation.WARM
         );

      return switch (var7) {
         case WARM -> new Social.Plan(
         var7,
         var2.temperament == Social.Temperament.RESERVED ? SocialGesture.HERE : SocialGesture.WAVE,
         var3.temperament == Social.Temperament.FRIENDLY ? SocialGesture.CLAP : SocialGesture.WAVE
      );
         case NEUTRAL -> new Social.Plan(var7, SocialGesture.POINT, SocialGesture.WAVE);
         case AVOID -> new Social.Plan(var7, SocialGesture.NONE, SocialGesture.NONE);
      };
   }

   static boolean step(Walker var0, ServerLevel var1) {
      long var2 = var1.getGameTime();
      if (!var0.social.faction.isEmpty()
         && var2 >= var0.social.nextEncounter
         && Greeting.eligible(var0)
         && Math.floorMod(var2 + (long)var0.getUUID().hashCode(), 80) == 0
         && ModList.get().isLoaded("emotecraft")) {
         List<Walker> var4 = var1.getEntitiesOfClass(
            Walker.class,
            var0.getBoundingBox().inflate(4.5, 1.0, 4.5),
            var3 -> var3 != var0
                  && !var3.social.faction.isEmpty()
                  && var2 >= var3.social.nextEncounter
                  && Greeting.canPair(var0, var3)
                  && plan(var0, var3).relation != Social.Relation.AVOID
         );
         Optional<Walker> var5 = var4.stream().min(Comparator.<Walker>comparingDouble(var0::distanceToSqr).thenComparing(Entity::getUUID));
         if (var5.isEmpty()) {
            var0.social.nextEncounter = var2 + 120L;
            return false;
         } else {
            Walker var6 = (Walker)var5.get();
            var0.social.nextEncounter = var2 + 940L;
            var6.social.nextEncounter = var2 + 940L;
            return Greeting.begin(var0, var6, plan(var0, var6), true);
         }
      } else {
         return false;
      }
   }

   CompoundTag save() {
      CompoundTag var1 = new CompoundTag();
      var1.putString("Faction", this.faction);
      var1.putString("Temperament", this.temperament.name());
      var1.putLong("NextEncounter", this.nextEncounter);
      ListTag var2 = new ListTag();
      this.preferences.forEach((var1x, var2x) -> {
         CompoundTag var3 = new CompoundTag();
         var3.putUUID("Walker", var1x);
         var3.putString("Affinity", var2x.name());
         var2.add(var3);
      });
      var1.put("Pairs", var2);
      return var1;
   }

   void load(CompoundTag var1) {
      this.assign(var1.getString("Faction"), var1.getString("Temperament"));
      this.nextEncounter = Math.max(0L, var1.getLong("NextEncounter"));
      this.preferences.clear();
      ListTag var2 = var1.getList("Pairs", 10);

      for (int var3 = 0; var3 < Math.min(24, var2.size()); var3++) {
         CompoundTag var4 = var2.getCompound(var3);
         if (var4.hasUUID("Walker")) {
            try {
               this.prefer(var4.getUUID("Walker"), Social.Affinity.valueOf(var4.getString("Affinity")));
            } catch (IllegalArgumentException var6) {
            }
         }
      }
   }

   static enum Affinity {
      FRIEND,
      AVOID,
      DEFAULT;
   }

   static record Plan(Social.Relation relation, SocialGesture lead, SocialGesture reply) {
   }

   static enum Relation {
      WARM,
      NEUTRAL,
      AVOID;
   }

   static enum Temperament {
      FRIENDLY,
      RESERVED,
      WARY,
      NEUTRAL;

      static Social.Temperament parse(String var0) {
         try {
            return valueOf(var0.toUpperCase(Locale.ROOT));
         } catch (IllegalArgumentException var2) {
            return NEUTRAL;
         }
      }
   }
}

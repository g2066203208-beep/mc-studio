package dev.realwalkers;

import angelgate.Gate;
import dev.cloudwindow.NativeCloud;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityType.Builder;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("realwalkers")
public final class Walkers {
   public static final String ID = "realwalkers";
   private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, "realwalkers");
   public static final Supplier<EntityType<Walker>> TYPE = ENTITIES.register(
      "walker",
      () -> Builder.of(Walker::new, MobCategory.MISC).sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(8).updateInterval(3).build("realwalkers:walker")
   );

   public static final Supplier<EntityType<dev.realwalkers.transport.Handcart>> HANDCART = ENTITIES.register(
      "handcart",
      () -> Builder.of(dev.realwalkers.transport.Handcart::new, MobCategory.MISC).sized(.88F, .87F).clientTrackingRange(10).updateInterval(2).build("realwalkers:handcart")
   );

   public Walkers(IEventBus var1) {
      RestoredUndeadItems.register(var1);
      InspectionLens.register(var1);
      dev.realwalkers.encounter.GodoneRestraints.register(var1);
      WhiteTowerArmor.register(var1);
      ENTITIES.register(var1);
      new Gate(var1);
      new NativeCloud(var1);
      var1.addListener(this::attributes);
      var1.addListener(ActorSync::register);
      var1.addListener(dev.realwalkers.worldgen.JjThunderQaPack::register);
      NeoForge.EVENT_BUS.addListener(ActorSync::tick);
      NeoForge.EVENT_BUS.addListener(Battle::tick);
      NeoForge.EVENT_BUS.addListener(Battle::register);
      NeoForge.EVENT_BUS.addListener(Battle::damage);
      NeoForge.EVENT_BUS.addListener(Battle::death);
      NeoForge.EVENT_BUS.addListener(WalkerCommands::register);
      NeoForge.EVENT_BUS.addListener(FactionStarts::register);
      NeoForge.EVENT_BUS.addListener(SocialCommands::register);
      NeoForge.EVENT_BUS.addListener(FactionStarts::login);
      NeoForge.EVENT_BUS.addListener(StarterSettlements::noteNewWorld);
      NeoForge.EVENT_BUS.addListener(StarterSettlements::generate);
      NeoForge.EVENT_BUS.addListener(StarterSettlements::safeSpawn);
      if (Duel.ENABLED) {
         NeoForge.EVENT_BUS.addListener(Duel::guard);
         NeoForge.EVENT_BUS.addListener(Duel::death);
      }
   }

   private void attributes(EntityAttributeCreationEvent var1) {
      var1.put(
         TYPE.get(),
         Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 20.0)
            .add(Attributes.ATTACK_DAMAGE, 1.0)
            .add(Attributes.ATTACK_SPEED, 4.0)
            .add(Attributes.MOVEMENT_SPEED, 0.25)
            .add(Attributes.FOLLOW_RANGE, 40.0)
            .build()
      );
   }
}

package dev.realwalkers;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedData.Factory;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.level.BlockEvent.BreakEvent;
import net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;

@EventBusSubscriber(
   modid = "realwalkers"
)
public final class RobotWorkshop {
   static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("realwalkers", "robot_workshop"));
   private static final int STRIDE = 512;
   private static final int COLUMNS = 128;
   private static final int FLOOR = 80;
   private static final int HALF = 12;
   private static final int MAX_HEIGHT = 28;
   private static final String BACK = "realwalkers_robot_workshop_return";

   private RobotWorkshop() {
   }

   private static RobotWorkshop.Plots plots(ServerLevel var0) {
      return (RobotWorkshop.Plots)var0.getServer().overworld().getDataStorage().computeIfAbsent(RobotWorkshop.Plots.FACTORY, "realwalkers_robot_workshop");
   }

   private static boolean permitted(ServerPlayer var0, BlockPos var1) {
      RobotWorkshop.Plot var2 = plots(var0.serverLevel()).find(var0.getUUID());
      return var2 != null && var2.build(var1);
   }

   @SubscribeEvent
   public static void register(RegisterCommandsEvent var0) {
      var0.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("robotworkshop")
                  .executes(var0x -> RobotAssembly.open(((CommandSourceStack)var0x.getSource()).getPlayerOrException())))
               .then(Commands.literal("leave").executes(var0x -> leave(((CommandSourceStack)var0x.getSource()).getPlayerOrException())))
         );
   }

   static BlockPos assemblyOrigin(ServerPlayer var0) {
      RobotWorkshop.Plot var1 = plots(var0.serverLevel()).allocate(var0.getUUID());
      return new BlockPos(var1.x(), 120, var1.z());
   }

   private static int leave(ServerPlayer var0) {
      if (!var0.level().dimension().equals(LEVEL)) {
         return 0;
      } else {
         CompoundTag var1 = var0.getPersistentData().getCompound("realwalkers_robot_workshop_return");
         ResourceLocation var2 = ResourceLocation.tryParse(var1.getString("dim"));
         ServerLevel var3 = var2 == null ? null : var0.server.getLevel(ResourceKey.create(Registries.DIMENSION, var2));
         boolean var4;
         if (var3 != null && !var3.dimension().equals(LEVEL)) {
            var4 = var0.teleportTo(var3, var1.getDouble("x"), var1.getDouble("y"), var1.getDouble("z"), Set.of(), var1.getFloat("yaw"), var1.getFloat("pitch"));
         } else {
            ServerLevel var5 = var0.server.overworld();
            BlockPos var6 = var5.getSharedSpawnPos();
            var4 = var0.teleportTo(var5, (double)var6.getX() + 0.5, (double)var6.getY(), (double)var6.getZ() + 0.5, Set.of(), 0.0F, 0.0F);
         }

         if (var4) {
            var0.getPersistentData().remove("realwalkers_robot_workshop_return");
            var0.sendSystemMessage(Component.literal("已返回原世界。"));
         }

         return var4 ? 1 : 0;
      }
   }

   @SubscribeEvent
   public static void onClone(Clone var0) {
      if (var0.getOriginal().getPersistentData().contains("realwalkers_robot_workshop_return")) {
         var0.getEntity()
            .getPersistentData()
            .put("realwalkers_robot_workshop_return", var0.getOriginal().getPersistentData().getCompound("realwalkers_robot_workshop_return").copy());
      }
   }

   @SubscribeEvent
   public static void tick(Post var0) {
      if (var0.getEntity() instanceof ServerPlayer var1 && var1.level().dimension().equals(LEVEL) && var1.tickCount % 10 == 0) {
         RobotWorkshop.Plot var5 = plots(var1.serverLevel()).find(var1.getUUID());
         if (var5 == null) {
            leave(var1);
            return;
         }

         BlockPos var3 = var1.blockPosition();
         if (Math.abs(var3.getX() - var5.x()) > 15 || Math.abs(var3.getZ() - var5.z()) > 15 || var3.getY() < 76 || var3.getY() > 111) {
            BlockPos var4 = var5.entry();
            var1.teleportTo((double)var4.getX() + 0.5, (double)var4.getY(), (double)var4.getZ() + 0.5);
            var1.resetFallDistance();
         }

         return;
      }
   }

   @SubscribeEvent
   public static void breakBlock(BreakEvent var0) {
      if (var0.getPlayer() instanceof ServerPlayer var1 && var1.level().dimension().equals(LEVEL) && !permitted(var1, var0.getPos())) {
         var0.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void placeBlock(EntityPlaceEvent var0) {
      if (var0.getEntity() instanceof ServerPlayer var1 && var1.level().dimension().equals(LEVEL) && !permitted(var1, var0.getPos())) {
         var0.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void use(RightClickBlock var0) {
      if (var0.getEntity() instanceof ServerPlayer var1 && var1.level().dimension().equals(LEVEL)) {
         RobotWorkshop.Plot var3 = plots(var1.serverLevel()).find(var1.getUUID());
         if (var3 == null || !var3.room(var0.getPos())) {
            var0.setCanceled(true);
         }
      }
   }

   public static void main(String[] var0) {
      RobotWorkshop.Plot var1 = new RobotWorkshop.Plot(0);
      RobotWorkshop.Plot var2 = new RobotWorkshop.Plot(1);
      RobotWorkshop.Plot var3 = new RobotWorkshop.Plot(128);
      if (var1.x() != var2.x()
         && var3.z() != var1.z()
         && !var1.room(var2.center())
         && !var1.build(var1.entry())
         && !var1.build(var1.center())
         && var1.build(var1.center().above())
         && !var1.room(var1.center().offset(13, 1, 0))) {
         System.out.println("ROBOT_WORKSHOP_OK independent plots, creation floor and entry protection");
      } else {
         throw new AssertionError();
      }
   }

   static record Plot(int id) {
      int x() {
         return 512 * (this.id % 128);
      }

      int z() {
         return 512 * (this.id / 128);
      }

      BlockPos center() {
         return new BlockPos(this.x(), 80, this.z());
      }

      BlockPos entry() {
         return this.center().offset(0, 1, -9);
      }

      boolean room(BlockPos var1) {
         return Math.abs(var1.getX() - this.x()) <= 12 && Math.abs(var1.getZ() - this.z()) <= 12 && var1.getY() >= 80 && var1.getY() <= 108;
      }

      boolean build(BlockPos var1) {
         return this.room(var1) && var1.getY() > 80 && (Math.abs(var1.getX() - this.entry().getX()) > 1 || Math.abs(var1.getZ() - this.entry().getZ()) > 1);
      }
   }

   static final class Plots extends SavedData {
      static final Factory<RobotWorkshop.Plots> FACTORY = new Factory<>(RobotWorkshop.Plots::new, RobotWorkshop.Plots::load);
      final Map<UUID, Integer> ids = new HashMap<>();
      int next;

      RobotWorkshop.Plot find(UUID var1) {
         Integer var2 = this.ids.get(var1);
         return var2 == null ? null : new RobotWorkshop.Plot(var2);
      }

      RobotWorkshop.Plot allocate(UUID var1) {
         RobotWorkshop.Plot var2 = this.find(var1);
         if (var2 != null) {
            return var2;
         } else if (this.next >= 16384) {
            throw new IllegalStateException("Robot workshop plot limit reached");
         } else {
            int var3 = this.next++;
            this.ids.put(var1, var3);
            this.setDirty();
            return new RobotWorkshop.Plot(var3);
         }
      }

      private static RobotWorkshop.Plots load(CompoundTag var0, Provider var1) {
         RobotWorkshop.Plots var2 = new RobotWorkshop.Plots();
         var2.next = var0.getInt("next");
         CompoundTag var3 = var0.getCompound("rooms");

         for (String var5 : var3.getAllKeys()) {
            try {
               int var6 = var3.getInt(var5);
               if (var6 >= 0 && var6 < 16384) {
                  var2.ids.put(UUID.fromString(var5), var6);
                  var2.next = Math.max(var2.next, var6 + 1);
               }
            } catch (IllegalArgumentException var7) {
            }
         }

         return var2;
      }

      public CompoundTag save(CompoundTag var1, Provider var2) {
         CompoundTag var3 = new CompoundTag();

         for (Entry var5 : this.ids.entrySet()) {
            var3.putInt(((UUID)var5.getKey()).toString(), (Integer)var5.getValue());
         }

         var1.put("rooms", var3);
         var1.putInt("next", this.next);
         return var1;
      }
   }
}

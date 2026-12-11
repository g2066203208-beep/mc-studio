package dev.realwalkers;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityEvent.Size;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(
   modid = "realwalkers"
)
public final class RobotBody {
   static final String TAG = "realwalkers_robot";
   static final double UNIT = 0.1875;
   private static final TagKey<Block> FRAME_LIGHT = frameTag("light");
   private static final TagKey<Block> FRAME_MEDIUM = frameTag("medium");
   private static final TagKey<Block> FRAME_HEAVY = frameTag("heavy");
   private static final ResourceLocation HP_ID = ResourceLocation.fromNamespaceAndPath("realwalkers", "robot_chest_hp");
   private static final Map<Player, RobotBody.Shape> SERVER = new WeakHashMap<>();
   private static final Map<UUID, RobotBody.Shape> CLIENT = new HashMap<>();
   private static final boolean VOXEL_COLLISION = Boolean.getBoolean("realwalkers.robot.voxelCollision");

   private static TagKey<Block> frameTag(String var0) {
      return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("realwalkers", "robot_frame_" + var0));
   }

   private static int structuralHp(BlockState var0) {
      if (var0.is(FRAME_HEAVY)) {
         return 4;
      } else if (var0.is(FRAME_MEDIUM)) {
         return 3;
      } else {
         return var0.is(FRAME_LIGHT) ? 2 : 0;
      }
   }

   private RobotBody() {
   }

   public static RobotBody.Shape shape(Entity var0) {
      if (var0 instanceof Player var1) {
         if (var1.level().isClientSide) {
            return CLIENT.get(var1.getUUID());
         } else {
            return var1.getTags().contains("realwalkers_robot") ? SERVER.get(var1) : null;
         }
      } else {
         return null;
      }
   }

   public static boolean active(Entity var0) {
      return shape(var0) != null;
   }

   public static boolean empty(Entity var0) {
      RobotBody.Shape var1 = shape(var0);
      return var1 != null && var1.boxes.isEmpty();
   }

   static void acceptClient(Player var0, RobotBody.Sync var1) {
      if (var1.active) {
         CLIENT.put(var1.player, RobotBody.Shape.of(var1.cells));
      } else {
         CLIENT.remove(var1.player);
      }

      Player var2 = var0.level().getPlayerByUUID(var1.player);
      if (var2 != null) {
         var2.refreshDimensions();
      }
   }

   static void clearClient() {
      CLIENT.clear();
   }

   static void apply(ServerPlayer var0, int[] var1) {
      RobotBody.Shape var2 = SERVER.get(var0);
      boolean var3 = false;
      AttributeInstance var4 = var0.getAttribute(Attributes.MAX_HEALTH);
      if (var4 != null) {
         var4.removeModifier(HP_ID);
      }

      if (var0.getTags().contains("realwalkers_robot")) {
         RobotBody.Shape var5 = RobotBody.Shape.of(var1);
         SERVER.put(var0, var5);
         var3 = var2 != null && !var2.boxes.isEmpty() && var5.boxes.isEmpty();
         if (var4 != null) {
            var4.addOrUpdateTransientModifier(new AttributeModifier(HP_ID, (double)var5.hp() - var4.getValue(), Operation.ADD_VALUE));
         }
      } else {
         SERVER.remove(var0);
      }

      var0.refreshDimensions();
      if (var0.getHealth() > var0.getMaxHealth()) {
         var0.setHealth(var0.getMaxHealth());
      }

      send(var0, null);
      if (var3 && var0.isAlive() && !var0.isCreative() && !var0.isSpectator()) {
         var0.kill();
      }
   }

   private static void send(ServerPlayer var0, ServerPlayer var1) {
      RobotBody.Shape var2 = SERVER.get(var0);
      RobotBody.Sync var3 = new RobotBody.Sync(var0.getUUID(), var2 != null, var2 == null ? null : var2.states);
      if (var1 == null) {
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(var0, var3, new CustomPacketPayload[0]);
      } else {
         PacketDistributor.sendToPlayer(var1, var3, new CustomPacketPayload[0]);
      }
   }

   public static void leaveForAngel(ServerPlayer var0) {
      if (var0.removeTag("realwalkers_robot")) {
         apply(var0, new int[RobotAssembly.CELLS.length]);
      }
   }

   static void hydrate(ServerPlayer var0) {
      if (var0.getTags().contains("realwalkers_robot")) {
         int[] var1 = RobotAssembly.readBody(var0);
         if (var1 != null) {
            apply(var0, var1);
         }
      }
   }

   @SubscribeEvent
   public static void sizes(Size var0) {
      RobotBody.Shape var1 = shape(var0.getEntity());
      if (var1 != null && (VOXEL_COLLISION || var1.boxes.isEmpty())) {
         float var2 = (float)var1.height();
         var0.setNewSize(EntityDimensions.scalable((float)var1.width, var2).withEyeHeight(Math.max(0.0F, var2 - 0.09F)));
      }
   }

   @SubscribeEvent
   public static void login(PlayerLoggedInEvent var0) {
      if (var0.getEntity() instanceof ServerPlayer var1) {
         hydrate(var1);
      }
   }

   @SubscribeEvent
   public static void clonePlayer(Clone var0) {
      if (var0.getOriginal().getTags().contains("realwalkers_robot")) {
         var0.getEntity().addTag("realwalkers_robot");
      }
   }

   @SubscribeEvent
   public static void respawn(PlayerRespawnEvent var0) {
      if (var0.getEntity() instanceof ServerPlayer var1) {
         hydrate(var1);
      }
   }

   @SubscribeEvent
   public static void watch(StartTracking var0) {
      if (var0.getEntity() instanceof ServerPlayer var1 && var0.getTarget() instanceof ServerPlayer var2 && var2.getTags().contains("realwalkers_robot")) {
         send(var2, var1);
      }
   }

   @SubscribeEvent
   public static void commands(RegisterCommandsEvent var0) {
      LiteralArgumentBuilder var1 = Commands.literal("robotform");

      for (String var5 : new String[]{"on", "off"}) {
         var1.then(
            Commands.literal(var5)
               .executes(
                  var1x -> {
                     ServerPlayer var2 = ((CommandSourceStack)var1x.getSource()).getPlayerOrException();
                     int[] var3 = RobotAssembly.readBody(var2);
                     if (var3 == null) {
                        return 0;
                     } else {
                        if (var5.equals("on")) {
                           var2.addTag("realwalkers_robot");
                        } else {
                           var2.removeTag("realwalkers_robot");
                        }

                        apply(var2, var3);
                        ((CommandSourceStack)var1x.getSource())
                           .sendSuccess(
                              () -> Component.literal(
                                    "机械试用: "
                                       + var5
                                       + "；占用件 "
                                       + (shape(var2) == null ? 0L : Arrays.stream(var3).filter(var0xxx -> !Block.stateById(var0xxx).isAir()).count())
                                       + "；最大生命 "
                                       + var2.getMaxHealth()
                                 ),
                              false
                           );
                        return 1;
                     }
                  }
               )
         );
      }

      var0.getDispatcher().register(var1);
   }

   public static Vec3 move(Entity var0, Vec3 var1) {
      RobotBody.Shape var2 = shape(var0);
      if (var2 != null && (VOXEL_COLLISION || var2.boxes.isEmpty())) {
         if (!var2.boxes.isEmpty() && !(var1.lengthSqr() < 1.0E-12)) {
            AABB[] var3 = new AABB[var2.boxes.size()];
            int var4 = Math.floorMod(Math.round(var0.getYRot() / 90.0F), 4);

            for (int var5 = 0; var5 < var3.length; var5++) {
               var3[var5] = rotate(var2.boxes.get(var5), var4).move(var0.position());
            }

            double var11 = var1.x;
            double var7 = var1.y;
            double var9 = var1.z;
            var7 = axis(var0, var3, Axis.Y, var7, 0.0, 0.0, 0.0);
            if (Math.abs(var11) >= Math.abs(var9)) {
               var11 = axis(var0, var3, Axis.X, var11, 0.0, var7, 0.0);
               var9 = axis(var0, var3, Axis.Z, var9, var11, var7, 0.0);
            } else {
               var9 = axis(var0, var3, Axis.Z, var9, 0.0, var7, 0.0);
               var11 = axis(var0, var3, Axis.X, var11, 0.0, var7, var9);
            }

            return new Vec3(var11, var7, var9);
         } else {
            return var1;
         }
      } else {
         return null;
      }
   }

   private static double axis(Entity var0, AABB[] var1, Axis var2, double var3, double var5, double var7, double var9) {
      if (Math.abs(var3) < 1.0E-7) {
         return 0.0;
      } else {
         for (AABB var14 : var1) {
            AABB var15 = var14.move(var5, var7, var9);
            double var16 = var2 == Axis.X ? var3 : 0.0;
            double var18 = var2 == Axis.Y ? var3 : 0.0;
            double var20 = var2 == Axis.Z ? var3 : 0.0;
            var3 = Shapes.collide(var2, var15, var0.level().getBlockCollisions(var0, var15.expandTowards(var16, var18, var20)), var3);
            if (Math.abs(var3) < 1.0E-7) {
               return 0.0;
            }
         }

         return var3;
      }
   }

   private static AABB rotate(AABB var0, int var1) {
      return switch (var1) {
         case 1 -> new AABB(-var0.maxZ, var0.minY, var0.minX, -var0.minZ, var0.maxY, var0.maxX);
         case 2 -> new AABB(-var0.maxX, var0.minY, -var0.maxZ, -var0.minX, var0.maxY, -var0.minZ);
         case 3 -> new AABB(var0.minZ, var0.minY, -var0.maxX, var0.maxZ, var0.maxY, -var0.minX);
         default -> var0;
      };
   }

   public static record Shape(int[] states, List<AABB> boxes, int bottom, int top, int frameHealth, double width) {
      static RobotBody.Shape of(int[] var0) {
         int[] var1 = (int[])var0.clone();
         int var2 = 10;
         int var3 = -1;
         int var4 = 0;
         double var5 = 0.0;

         for (int var7 = 0; var7 < var1.length; var7++) {
            BlockState var8 = Block.stateById(var1[var7]);
            if (!var8.isAir()) {
               RobotAssembly.Cell var9 = RobotAssembly.CELLS[var7];
               var2 = Math.min(var2, var9.y());
               var3 = Math.max(var3, var9.y());
               if (var9.part().equals("躯干")) {
                  var4 += RobotBody.structuralHp(var8);
               }

               var5 = Math.max(
                  var5,
                  Math.max(
                     (double)Math.max(Math.abs(var9.x() - 1), Math.abs(var9.x())), Math.max(Math.abs((double)var9.z() - 0.5), Math.abs((double)var9.z() + 0.5))
                  )
               );
            }
         }

         if (var3 < 0) {
            return new RobotBody.Shape(var1, List.of(), 0, 0, 0, 0.0);
         } else {
            ArrayList var15 = new ArrayList();

            for (int var16 = var2; var16 <= var3; var16++) {
               for (int var17 = 0; var17 < 2; var17++) {
                  int var10 = -2;

                  for (int var11 = -1; var11 <= 3; var11++) {
                     boolean var12 = false;

                     for (int var13 = 0; var13 < var1.length; var13++) {
                        RobotAssembly.Cell var14 = RobotAssembly.CELLS[var13];
                        if (var14.x() == var11 && var14.y() == var16 && var14.z() == var17) {
                           var12 = !Block.stateById(var1[var13]).isAir();
                           break;
                        }
                     }

                     if (var12 && var10 == -2) {
                        var10 = var11;
                     }

                     if (!var12 && var10 != -2) {
                        var15.add(
                           new AABB(
                              (double)(var10 - 1) * 0.1875,
                              (double)(var16 - var2) * 0.1875,
                              ((double)var17 - 0.5) * 0.1875,
                              (double)var11 * 0.1875 - 0.1875,
                              (double)(var16 - var2 + 1) * 0.1875,
                              ((double)var17 + 0.5) * 0.1875
                           )
                        );
                        var10 = -2;
                     }
                  }
               }
            }

            return new RobotBody.Shape(var1, List.copyOf(var15), var2, var3 + 1, var4, 2.0 * var5 * 0.1875);
         }
      }

      double height() {
         return this.boxes.isEmpty() ? 0.0 : (double)(this.top - this.bottom) * 0.1875;
      }

      float hp() {
         return (float)Math.max(1, this.frameHealth);
      }
   }

   static record Sync(UUID player, boolean active, int[] cells) implements CustomPacketPayload {
      static final Type<RobotBody.Sync> TYPE = new Type(ResourceLocation.fromNamespaceAndPath("realwalkers", "robot_body"));
      static final StreamCodec<RegistryFriendlyByteBuf, RobotBody.Sync> CODEC = StreamCodec.of((var0, var1) -> {
         var0.writeUUID(var1.player);
         var0.writeBoolean(var1.active);
         if (var1.active) {
            for (int var5 : var1.cells) {
               var0.writeVarInt(var5);
            }
         }
      }, var0 -> {
         UUID var1 = var0.readUUID();
         boolean var2 = var0.readBoolean();
         int[] var3 = new int[RobotAssembly.CELLS.length];
         if (var2) {
            for (int var4 = 0; var4 < var3.length; var4++) {
               var3[var4] = var0.readVarInt();
            }
         }

         return new RobotBody.Sync(var1, var2, var3);
      });

      public Type<RobotBody.Sync> type() {
         return TYPE;
      }
   }
}

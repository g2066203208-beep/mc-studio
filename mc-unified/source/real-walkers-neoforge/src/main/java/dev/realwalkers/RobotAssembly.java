package dev.realwalkers;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.decoration.encasing.EncasableBlock;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(
   modid = "realwalkers"
)
public final class RobotAssembly {
   static final RobotAssembly.Cell[] CELLS;
   static final boolean BODY_USE_ENABLED = false;
   static final int USE_INSTALLED_BLOCK = -64;
   private static final WeakHashMap<ServerPlayer, Long> last;
   static volatile RobotAssembly.View delivered;
   private static final WeakHashMap<ServerPlayer, RobotAssembly.Remote> remote;
   private static final int ASSEMBLY_FLAGS = 18;

   public static boolean permitsMenu(Player var0, Level var1, BlockPos var2, Block var3) {
      if (!(var0 instanceof ServerPlayer var4)) {
         return false;
      } else {
         RobotAssembly.Remote var5 = remote.get(var4);
         return var5 != null
            && var5.menu == var4.containerMenu
            && var5.level == var1
            && var5.spot.equals(var2)
            && var5.block == var3
            && var1.getBlockState(var2).is(var3);
      }
   }

   private RobotAssembly() {
   }

   private static ResourceLocation id(String var0) {
      return ResourceLocation.fromNamespaceAndPath("realwalkers", var0);
   }

   @SubscribeEvent
   public static void register(RegisterPayloadHandlersEvent var0) {
      PayloadRegistrar var1 = var0.registrar("1");
      var1.playToServer(RobotAssembly.Edit.TYPE, RobotAssembly.Edit.CODEC, (var0x, var1x) -> {
         if (var1x.player() instanceof ServerPlayer var2) {
            var1x.enqueueWork(() -> receive(var2, var0x));
         }
      });
      var1.playToClient(RobotAssembly.View.TYPE, RobotAssembly.View.CODEC, (var0x, var1x) -> var1x.enqueueWork(() -> {
            delivered = var0x;
            return var0x;
         }));
      var1.playToClient(RobotBody.Sync.TYPE, RobotBody.Sync.CODEC, (var0x, var1x) -> var1x.enqueueWork(() -> RobotBody.acceptClient(var1x.player(), var0x)));
   }

   static boolean wrench(ItemStack var0) {
      return !var0.isEmpty() && ResourceLocation.fromNamespaceAndPath("create", "wrench").equals(BuiltInRegistries.ITEM.getKey(var0.getItem()));
   }

   static boolean pickableItem(ItemStack var0) {
      return !var0.isEmpty() && (var0.getItem() instanceof BlockItem || wrench(var0));
   }

   static int open(ServerPlayer var0) {
      return receive(var0, new RobotAssembly.Edit(-1, -1));
   }

   static int[] readBody(ServerPlayer var0) {
      ServerLevel var1 = var0.server.getLevel(RobotWorkshop.LEVEL);
      if (var1 == null) {
         return null;
      } else {
         BlockPos var2 = RobotWorkshop.assemblyOrigin(var0);
         int[] var3 = new int[CELLS.length];

         for (int var4 = 0; var4 < CELLS.length; var4++) {
            var3[var4] = Block.getId(var1.getBlockState(CELLS[var4].world(var2)));
         }

         return var3;
      }
   }

   private static boolean samePart(RobotAssembly.Cell var0, BlockPos var1, BlockPos var2) {
      for (RobotAssembly.Cell var6 : CELLS) {
         if (var6.part().equals(var0.part()) && var6.world(var1).equals(var2)) {
            return true;
         }
      }

      return false;
   }

   private static void installBed(ServerPlayer var0, ServerLevel var1, BlockPos var2, RobotAssembly.Cell var3, BlockPos var4, BedBlock var5, ItemStack var6) {
      if (!var1.getBlockState(var4).isAir()) {
         var0.sendSystemMessage(Component.literal("先腾出床尾和床头的格子。"));
      } else {
         Direction var7 = var0.getDirection();

         for (Direction var11 : new Direction[]{var7, var7.getClockWise(), var7.getCounterClockWise(), var7.getOpposite()}) {
            BlockPos var12 = var4.relative(var11);
            if (samePart(var3, var2, var12) && var1.getBlockState(var12).isAir()) {
               BlockState var13 = (BlockState)var5.defaultBlockState().setValue(BedBlock.FACING, var11);
               EnumProperty var14 = BedBlock.PART;
               BedPart var15 = BedPart.HEAD;
               BedPart var16 = BedPart.FOOT;
               if (!var1.setBlock(var4, (BlockState)var13.setValue(var14, var16), 18)) {
                  return;
               }

               if (!var1.setBlock(var12, (BlockState)var13.setValue(var14, var15), 18)) {
                  var1.setBlock(var4, Blocks.AIR.defaultBlockState(), 18);
                  return;
               }

               if (!var0.getAbilities().instabuild) {
                  var6.shrink(1);
               }

               LogUtils.getLogger().info("Robot bed installed foot={} head={}", var4, var12);
               return;
            }
         }

         var0.sendSystemMessage(Component.literal("床需要同一部位的两格水平相邻空位。"));
      }
   }

   private static boolean removeBedPair(ServerLevel var0, BlockPos var1, RobotAssembly.Cell var2, BlockPos var3, BlockState var4) {
      EnumProperty var5 = BedBlock.PART;
      DirectionProperty var6 = BedBlock.FACING;
      Direction var7 = (Direction)var4.getValue(var6);
      BlockPos var8 = var3.relative(var4.getValue(var5) == BedPart.FOOT ? var7 : var7.getOpposite());
      if (!var0.setBlock(var3, Blocks.AIR.defaultBlockState(), 18)) {
         return false;
      } else {
         if (samePart(var2, var1, var8)) {
            BlockState var9 = var0.getBlockState(var8);
            if (var9.is(var4.getBlock())
               && var9.getValue(var6) == var7
               && var9.getValue(var5) != var4.getValue(var5)
               && !var0.setBlock(var8, Blocks.AIR.defaultBlockState(), 18)) {
               var0.setBlock(var3, var4, 18);
               return false;
            }
         }

         LogUtils.getLogger().info("Robot bed removed source={} paired={}", var3, var8);
         return true;
      }
   }

   static int facingCell(int var0, Direction var1) {
      return var1 == null ? var0 : var0 + CELLS.length * (var1.get3DDataValue() + 1);
   }

   private static BlockState oriented(BlockState var0, Direction var1, Direction var2) {
      Direction var3 = var1.getAxis().isHorizontal() ? var1 : var2;
      DirectionProperty var4 = BlockStateProperties.FACING;
      DirectionProperty var5 = BlockStateProperties.HORIZONTAL_FACING;
      EnumProperty var6 = BlockStateProperties.AXIS;
      EnumProperty var7 = BlockStateProperties.HORIZONTAL_AXIS;
      if (var0.hasProperty(var4) && var4.getPossibleValues().contains(var1)) {
         return (BlockState)var0.setValue(var4, var1);
      } else if (var0.hasProperty(var5)) {
         return (BlockState)var0.setValue(var5, var3);
      } else if (var0.hasProperty(var6)) {
         return (BlockState)var0.setValue(var6, var1.getAxis());
      } else {
         return var0.hasProperty(var7) ? (BlockState)var0.setValue(var7, var3.getAxis()) : var0;
      }
   }

   private static int receive(ServerPlayer var0, RobotAssembly.Edit var1) {
      if (!var0.isSpectator() && var1.inventory != -64) {
         long var2 = var0.serverLevel().getGameTime();
         Long var4 = last.get(var0);
         if (var4 != null && var4 == var2) {
            return 0;
         } else {
            last.put(var0, var2);
            ServerLevel var5 = var0.server.getLevel(RobotWorkshop.LEVEL);
            if (var5 == null) {
               var0.sendSystemMessage(Component.literal("后台装配维度尚未加载。"));
               return 0;
            } else {
               BlockPos var6 = RobotWorkshop.assemblyOrigin(var0);
               int var7 = var1.cell < 0 ? 0 : var1.cell / CELLS.length;
               if (var7 > 6) {
                  return 0;
               } else {
                  Direction var8 = var7 == 0 ? null : Direction.from3DDataValue(var7 - 1);
                  if (var1.cell >= 0) {
                     var1 = new RobotAssembly.Edit(var1.cell % CELLS.length, var1.inventory);
                  }

                  if (var1.cell >= 0 && var1.cell < CELLS.length) {
                     BlockPos var9 = CELLS[var1.cell].world(var6);
                     BlockState var10 = var5.getBlockState(var9);
                     BlockEntity var11 = var5.getBlockEntity(var9);
                     int var12 = var1.inventory <= -2 && var1.inventory >= -37 ? -2 - var1.inventory : var1.inventory;
                     ItemStack var13 = var12 >= 0 && var12 < 36 ? var0.getInventory().getItem(var12) : ItemStack.EMPTY;
                     Direction var14 = var8 == null ? Direction.NORTH : var8;
                     BlockHitResult var15 = new BlockHitResult(Vec3.atCenterOf(var9), var14, var9, false);
                     InteractionHand var16 = InteractionHand.MAIN_HAND;
                     if (var1.inventory == -64) {
                        if (var10.getBlock() instanceof BedBlock) {
                           var0.sendSystemMessage(Component.literal("床的睡觉和复活点联动还未启用。"));
                           return 0;
                        }

                        MenuProvider var39 = var10.getMenuProvider(var5, var9);
                        if (var39 == null && var11 instanceof MenuProvider var41) {
                           var39 = var41;
                        }

                        if (var39 != null) {
                           if (var0.openMenu(var39).isPresent()) {
                              remote.put(var0, new RobotAssembly.Remote(var5, var9, var10.getBlock(), var0.containerMenu));
                           }

                           return 1;
                        }

                        if (!(var10.getBlock() instanceof LeverBlock) && !(var10.getBlock() instanceof ButtonBlock)) {
                           var0.sendSystemMessage(Component.literal("这个方块的专用交互尚未接入。"));
                        } else {
                           var10.useWithoutItem(var5, var0, var15);
                        }
                     } else if (var1.inventory == -65 && !var10.isAir() && !(var10.getBlock() instanceof BedBlock)) {
                        BlockState var38 = var8 == null ? var10.rotate(Rotation.CLOCKWISE_90) : oriented(var10, var14, var0.getDirection());
                        if (var38 != var10) {
                           var5.setBlock(var9, var38, 18);
                        }
                     } else if (!var10.isAir() && wrench(var13) && var10.getBlock() instanceof IWrenchable var17) {
                        UseOnContext var37 = new UseOnContext(var5, var0, var16, var13, var15);
                        if (var1.inventory > -2) {
                           var17.onWrenched(var10, var37);
                        } else if (!(var11 instanceof Container var40) || var40.isEmpty()) {
                           var17.onSneakWrenched(var10, var37);
                        }
                     } else if (!var10.isAir()
                        && var1.inventory >= 0
                        && var13.getItem() instanceof BlockItem var18
                        && var10.getBlock() instanceof EncasableBlock var19
                        && BuiltInRegistries.BLOCK.getKey(var18.getBlock()).getPath().endsWith("_casing")) {
                        var19.tryEncase(var10, var5, var9, var13, var0, var16, var15);
                     } else {
                        label324: {
                           if (var11 instanceof Container var20 && !var20.isEmpty()) {
                              var0.sendSystemMessage(Component.literal("先把箱子或容器清空，再拆换。"));
                              break label324;
                           }

                           if (var1.inventory == -1 && !var10.isAir()) {
                              ItemStack var36 = new ItemStack(var10.getBlock().asItem());
                              if (!var36.isEmpty()) {
                                 if (var0.getInventory().getFreeSlot() < 0
                                    && !var0.getAbilities().instabuild
                                    && var0.getInventory().getSlotWithRemainingSpace(var36) < 0) {
                                    var0.sendSystemMessage(Component.literal("背包满了，方块没拆。"));
                                 } else if ((
                                       var10.getBlock() instanceof BedBlock
                                          ? removeBedPair(var5, var6, CELLS[var1.cell], var9, var10)
                                          : var5.setBlock(var9, Blocks.AIR.defaultBlockState(), 18)
                                    )
                                    && !var0.getAbilities().instabuild
                                    && !var0.getInventory().add(var36)) {
                                    var0.drop(var36, false);
                                 }
                              }
                           } else if (var1.inventory >= 0
                              && var13.getItem() instanceof BlockItem var21
                              && var21.getBlock() instanceof BedBlock var22
                              && var13.getComponentsPatch().isEmpty()) {
                              installBed(var0, var5, var6, CELLS[var1.cell], var9, var22, var13);
                           } else if (var1.inventory >= 0 && var10.getBlock() instanceof BedBlock) {
                              var0.sendSystemMessage(Component.literal("先拆下整张床，再放其他方块。"));
                           } else if (var1.inventory >= 0 && var1.inventory < 36) {
                              ItemStack var35 = var0.getInventory().getItem(var1.inventory);
                              if (!var35.isEmpty()
                                 && var35.getItem() instanceof BlockItem var24
                                 && var35.getComponentsPatch().isEmpty()
                                 && !var24.getBlock().defaultBlockState().isAir()) {
                                 ItemStack var42 = new ItemStack(var10.getBlock().asItem());
                                 BlockState var26 = var8 == null
                                    ? var24.getBlock().defaultBlockState()
                                    : oriented(var24.getBlock().defaultBlockState(), var14, var0.getDirection());
                                 boolean var27 = var10.getBlock() != var24.getBlock();
                                 if (!var27 && var26 != var10) {
                                    var5.setBlock(var9, var26, 18);
                                 }

                                 boolean var28 = var10.isAir()
                                    || !var42.isEmpty()
                                       && (
                                          var0.getAbilities().instabuild
                                             || var35.getCount() == 1
                                             || var0.getInventory().getFreeSlot() >= 0
                                             || var0.getInventory().getSlotWithRemainingSpace(var42) >= 0
                                       );
                                 if (!var28) {
                                    var0.sendSystemMessage(Component.literal("背包没有空间放拆下来的方块。"));
                                 } else if (var27 && var5.setBlock(var9, var26, 18)) {
                                    if (!var0.getAbilities().instabuild) {
                                       var35.shrink(1);
                                       if (!var42.isEmpty() && !var0.getInventory().add(var42)) {
                                          var0.drop(var42, false);
                                       }
                                    }

                                    LogUtils.getLogger()
                                       .info(
                                          "Robot assembly saved block cell={} position={} block={}",
                                          new Object[]{var1.cell, var9, BuiltInRegistries.BLOCK.getKey(var24.getBlock())}
                                       );
                                 }
                              }
                           }
                        }
                     }

                     var0.inventoryMenu.broadcastChanges();
                  }

                  int[] var29 = new int[CELLS.length];

                  for (int var30 = 0; var30 < CELLS.length; var30++) {
                     var29[var30] = Block.getId(var5.getBlockState(CELLS[var30].world(var6)));
                  }

                  PacketDistributor.sendToPlayer(var0, new RobotAssembly.View(var1.cell < 0, var29), new CustomPacketPayload[0]);
                  if (var0.getTags().contains("realwalkers_robot")) {
                     RobotBody.apply(var0, var29);
                  }

                  return 1;
               }
            }
         }
      } else {
         return 0;
      }
   }

   public static void main(String[] var0) {
      HashSet var1 = new HashSet();

      for (RobotAssembly.Cell var5 : CELLS) {
         var1.add(var5.world(BlockPos.ZERO));
      }

      if (var1.size() != 32) {
         throw new AssertionError();
      } else {
         System.out.println("ROBOT_ASSEMBLY_OK 32 unique block cells");
      }
   }

   static {
      ArrayList var0 = new ArrayList();

      for (int var1 = 0; var1 < 2; var1++) {
         for (int var2 = 8; var2 < 10; var2++) {
            for (int var3 = 0; var3 < 2; var3++) {
               var0.add(new RobotAssembly.Cell(var1, var2, var3, "头部"));
            }
         }
      }

      for (int var6 = 0; var6 < 2; var6++) {
         for (int var9 = 4; var9 < 8; var9++) {
            var0.add(new RobotAssembly.Cell(var6, var9, 0, "躯干"));
         }
      }

      for (int var4 : new int[]{-1, 2}) {
         for (int var5 = 4; var5 < 8; var5++) {
            var0.add(new RobotAssembly.Cell(var4, var5, 0, var4 < 0 ? "左臂" : "右臂"));
         }
      }

      for (int var8 = 0; var8 < 2; var8++) {
         for (int var11 = 0; var11 < 4; var11++) {
            var0.add(new RobotAssembly.Cell(var8, var11, 0, var8 == 0 ? "左腿" : "右腿"));
         }
      }

      CELLS = (RobotAssembly.Cell[]) var0.toArray(new RobotAssembly.Cell[0]);
      last = new WeakHashMap<>();
      remote = new WeakHashMap<>();
   }

   static record Cell(int x, int y, int z, String part) {
      BlockPos world(BlockPos var1) {
         return var1.offset(this.x, this.y, this.z);
      }
   }

   static record Edit(int cell, int inventory) implements CustomPacketPayload {
      static final Type<RobotAssembly.Edit> TYPE = new Type(RobotAssembly.id("robot_edit"));
      static final StreamCodec<RegistryFriendlyByteBuf, RobotAssembly.Edit> CODEC = StreamCodec.of((var0, var1) -> {
         var0.writeByte(var1.cell);
         var0.writeByte(var1.inventory);
      }, var0 -> {
         short var1 = var0.readUnsignedByte();
         return new RobotAssembly.Edit(var1 == 255 ? -1 : var1, var0.readByte());
      });

      public Type<RobotAssembly.Edit> type() {
         return TYPE;
      }
   }

   private static record Remote(ServerLevel level, BlockPos spot, Block block, AbstractContainerMenu menu) {
   }

   static record View(boolean open, int[] blocks) implements CustomPacketPayload {
      static final Type<RobotAssembly.View> TYPE = new Type(RobotAssembly.id("robot_view"));
      static final StreamCodec<RegistryFriendlyByteBuf, RobotAssembly.View> CODEC = StreamCodec.of((var0, var1) -> {
         var0.writeBoolean(var1.open);

         for (int var5 : var1.blocks) {
            var0.writeVarInt(var5);
         }
      }, var0 -> {
         boolean var1 = var0.readBoolean();
         int[] var2 = new int[RobotAssembly.CELLS.length];

         for (int var3 = 0; var3 < var2.length; var3++) {
            var2[var3] = var0.readVarInt();
         }

         return new RobotAssembly.View(var1, var2);
      });

      public Type<RobotAssembly.View> type() {
         return TYPE;
      }
   }
}

package angelgate;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityType.Builder;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockEvent.BreakEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Blocks;
import net.neoforged.neoforge.registries.DeferredRegister.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Gate {
   public static final String ID = "angel_cloud_gate";
   public static final ResourceKey<Level> HEAVEN = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("angel_cloud_gate", "heaven"));
   public static final int ALTITUDE = Integer.getInteger("angelgate.altitude", 96);
   public static final int HEAVEN_FLOOR = 127;
   public static final Blocks BLOCKS = DeferredRegister.createBlocks("angel_cloud_gate");
   public static final Items ITEMS = DeferredRegister.createItems("angel_cloud_gate");
   public static final DeferredBlock<Block> CLOUD_BLOCK = BLOCKS.register("cloud_block", () -> new TransparentBlock(Properties.of().noOcclusion().strength(0.45F).sound(SoundType.WOOL)));
   public static final DeferredItem<BlockItem> CLOUD_ITEM = ITEMS.registerSimpleBlockItem(CLOUD_BLOCK);
   public static final DeferredBlock<Gate.CloudPane> PANE = BLOCKS.register(
      "cloud_pane", () -> new Gate.CloudPane(Properties.of().noOcclusion().noCollission().strength(0.2F).noLootTable())
   );
   public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "angel_cloud_gate");
   public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Gate.PaneEntity>> PANE_ENTITY = BLOCK_ENTITIES.register(
      "cloud_pane", () -> Builder.of(Gate.PaneEntity::new, new Block[]{(Block)PANE.get()}).build(null)
   );
   static final Logger LOG = LoggerFactory.getLogger("angel_cloud_gate");
   static final VoxelShape PANE_SHAPE = Block.box(0.0, 1.0, 0.0, 16.0, 3.0, 16.0);
   static final Map<BlockPos, Gate.Opening> OPEN = new HashMap<>();
   static final Map<UUID, Boolean> ABOVE_TEST_PANE = new HashMap<>();
   static final Map<UUID, Boolean> ANGEL_MAYFLY = new HashMap<>();

   public Gate(IEventBus var1) {
      BLOCKS.register(var1);
      ITEMS.register(var1);
      BLOCK_ENTITIES.register(var1);
      var1.addListener(Gate::creative);
      NeoForge.EVENT_BUS.addListener(Gate::commands);
      NeoForge.EVENT_BUS.addListener(Gate::authorize);
      NeoForge.EVENT_BUS.addListener(Gate::timer);
      NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent event) -> stop());
   }

   public static boolean angel(Player var0) {
      return var0 != null && var0.getTeam() != null && var0.getTeam().getName().equals("angel");
   }

   static void authorize(BreakEvent var0) {
      if (var0.getState().is((Block)PANE.get()) && (!angel(var0.getPlayer()) || var0.getPlayer().isCreative())) {
         var0.setCanceled(true);
      }
   }

   static void creative(BuildCreativeModeTabContentsEvent var0) {
      if (var0.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
         var0.accept((ItemLike)CLOUD_ITEM.get());
      }
   }

   static void commands(RegisterCommandsEvent var0) {
      var0.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("angelgate").requires(var0x -> var0x.hasPermission(2)))
               .then(Commands.literal("setup").executes(var0x -> setup((CommandSourceStack)var0x.getSource())))
         );
   }

   static int setup(CommandSourceStack var0) throws CommandSyntaxException {
      ServerPlayer var1 = var0.getPlayerOrException();
      MinecraftServer var2 = var0.getServer();
      ServerLevel var3 = var2.overworld();
      ServerLevel var4 = var2.getLevel(HEAVEN);
      if (var4 == null) {
         var0.sendFailure(Component.literal("Heaven dimension is unavailable"));
         return 0;
      } else {
         ServerScoreboard var5 = var2.getScoreboard();
         PlayerTeam var6 = var5.getPlayerTeam("angel");
         if (var6 == null) {
            var6 = var5.addPlayerTeam("angel");
         }

         var5.addPlayerToTeam(var1.getScoreboardName(), var6);
         if (Boolean.getBoolean("angelgate.testFlyingStart")) {
            var1.getAbilities().mayfly = true;
            var1.getAbilities().flying = true;
            var1.onUpdateAbilities();
         }

         for (int var7 = -3; var7 <= 3; var7++) {
            for (int var8 = -3; var8 <= 3; var8++) {
               var3.setBlockAndUpdate(new BlockPos(var7, ALTITUDE, var8), ((Gate.CloudPane)PANE.get()).defaultBlockState());
               var3.setBlockAndUpdate(new BlockPos(var7, ALTITUDE - 3, var8), net.minecraft.world.level.block.Blocks.POLISHED_ANDESITE.defaultBlockState());
            }
         }

         BlockState var17 = ((Block)CLOUD_BLOCK.get()).defaultBlockState();

         for (int var18 = -7; var18 <= 7; var18++) {
            for (int var9 = -7; var9 <= 7; var9++) {
               int var10 = var18 * var18 + var9 * var9;
               if (var10 >= 32 && var10 <= 50) {
                  var4.setBlockAndUpdate(new BlockPos(var18, 138, var9), var17);
               }

               if (var10 >= 40 && var10 <= 47 && (Math.abs(var18) >= 5 || Math.abs(var9) >= 5)) {
                  var4.setBlockAndUpdate(new BlockPos(var18, 139, var9), var17);
               }
            }
         }

         for (int var11 : new int[]{-5, 5}) {
            for (int var15 : new int[]{-5, 5}) {
               for (int var16 = 128; var16 <= 137; var16++) {
                  var4.setBlockAndUpdate(new BlockPos(var11, var16, var15), var17);
               }
            }
         }

         for (int var20 = -2; var20 <= 2; var20++) {
            for (int var23 = -2; var23 <= 2; var23++) {
               if (Math.abs(var20) + Math.abs(var23) <= 2) {
                  var4.setBlockAndUpdate(new BlockPos(var20, 143, var23), var17);
               }
            }
         }

         for (int var21 = 10; var21 <= 18; var21++) {
            for (int var24 = -5; var24 <= 5; var24++) {
               double var26 = (double)((var21 - 14) * (var21 - 14)) / 25.0 + (double)(var24 * var24) / 28.0;
               if (var26 < 1.0) {
                  var4.setBlockAndUpdate(new BlockPos(var21, 130, var24), var17);
               }

               if (var26 < 0.62) {
                  var4.setBlockAndUpdate(new BlockPos(var21, 131, var24), var17);
               }
            }
         }

         var4.setBlockAndUpdate(new BlockPos(0, 126, 0), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
         var4.setBlockAndUpdate(new BlockPos(0, 127, 0), ((Gate.CloudPane)PANE.get()).defaultBlockState());
         var0.sendSuccess(() -> Component.literal("Angel team assigned; cloud pane at y=" + ALTITUDE + ", Heaven dimension prepared."), false);
         return 1;
      }
   }

   static void opened(ServerLevel var0, BlockPos var1, ServerPlayer var2) {
      boolean var3 = var0.dimension() == Level.OVERWORLD && var1.getY() == ALTITUDE && var1.getX() == 0 && var1.getZ() == 0;
      boolean var4 = var0.dimension() == HEAVEN && var1.getY() == 127 && var1.getX() == 0 && var1.getZ() == 0;
      if (angel(var2) && !var2.isCreative() && (var3 || var4) && var0.isEmptyBlock(var1) && !OPEN.containsKey(var1)) {
         ResourceKey var5 = var3 ? HEAVEN : Level.OVERWORLD;
         ServerLevel var6 = var0.getServer().getLevel(var5);
         BlockPos var7 = new BlockPos(0, var3 ? 127 : ALTITUDE, 0);
         if (var6 != null && var6.getBlockState(var7).is((Block)PANE.get())) {
            var6.setBlockAndUpdate(var7, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());

            Runnable var8;
            try {
               var8 = PortalBridge.open(
                  new PortalBridge.Aperture(
                     var0,
                     var1.immutable(),
                     var2.getUUID(),
                     new Vec3((double)var1.getX() + 0.5, (double)var1.getY() + 0.125, (double)var1.getZ() + 0.5),
                     new Vec3(1.0, 0.0, 0.0),
                     new Vec3(0.0, 0.0, var3 ? 1.0 : -1.0),
                     var5,
                     new Vec3(0.5, var3 ? 129.62 : (double)ALTITUDE - 0.24, 0.5)
                  )
               );
            } catch (RuntimeException var10) {
               LOG.warn("Cloud gate hook rejected opening", var10);
               var0.setBlockAndUpdate(var1, ((Gate.CloudPane)PANE.get()).defaultBlockState());
               if (var6.isEmptyBlock(var7)) {
                  var6.setBlockAndUpdate(var7, ((Gate.CloudPane)PANE.get()).defaultBlockState());
               }

               return;
            }

            OPEN.put(var1.immutable(), new Gate.Opening(var0, var1.immutable(), var6, var7, var8, var2.getUUID(), var0.getGameTime() + 230L));
            LOG.info(
               "ANGEL_GATE opened via actual survival break owner={} source={} entry={} exit={}",
               new Object[]{var2.getGameProfile().getName(), var1, var0.dimension().location(), var5.location()}
            );
            var2.displayClientMessage(Component.literal("Cloud gate opened"), true);
         } else {
            var0.setBlockAndUpdate(var1, ((Gate.CloudPane)PANE.get()).defaultBlockState());
         }
      } else {
         if (angel(var2) && var0.isEmptyBlock(var1)) {
            var0.setBlockAndUpdate(var1, ((Gate.CloudPane)PANE.get()).defaultBlockState());
         }
      }
   }

   static void timer(Post var0) {
      ServerLevel var1 = var0.getServer().overworld();
      CeGatePrewarm.tick(var0.getServer());

      for (ServerPlayer var3 : var0.getServer().getPlayerList().getPlayers()) {
         Abilities var4 = var3.getAbilities();
         if (angel(var3) && !var3.isCreative() && !var3.isSpectator()) {
            ANGEL_MAYFLY.putIfAbsent(var3.getUUID(), var4.mayfly);
            if (!var4.mayfly) {
               var4.mayfly = true;
               var3.onUpdateAbilities();
            }
         } else if (ANGEL_MAYFLY.containsKey(var3.getUUID())) {
            boolean var5 = ANGEL_MAYFLY.remove(var3.getUUID());
            if (!var3.isCreative() && !var3.isSpectator()) {
               var4.mayfly = var5;
               if (!var5) {
                  var4.flying = false;
               }

               var3.onUpdateAbilities();
            }
         }
      }

      for (ServerPlayer var8 : var1.players()) {
         boolean var10 = angel(var8)
            && var8.getY() >= (double)ALTITUDE + 0.2
            && var8.getY() < (double)(ALTITUDE + 8)
            && Math.abs(var8.getX() - 0.5) < 0.47
            && Math.abs(var8.getZ() - 0.5) < 0.47
            && var1.getBlockState(new BlockPos(0, ALTITUDE, 0)).is((Block)PANE.get());
         if (var10 && !ABOVE_TEST_PANE.getOrDefault(var8.getUUID(), false)) {
            LOG.info("ANGEL_GATE intact pane pass: feetY={} dimension={}", var8.getY(), var1.dimension().location());
         }

         ABOVE_TEST_PANE.put(var8.getUUID(), var10);
      }

      Iterator var7 = OPEN.values().iterator();

      while (var7.hasNext()) {
         Gate.Opening var9 = (Gate.Opening)var7.next();
         ServerPlayer var11 = var0.getServer().getPlayerList().getPlayer(var9.owner);
         if (var11 == null || !angel(var11) || var9.world.getGameTime() >= var9.expiry) {
            close(var9, "expired");
            var7.remove();
         }
      }
   }

   static void close(Gate.Opening var0, String var1) {
      try {
         var0.closeHole.run();
      } catch (RuntimeException var3) {
         LOG.warn("Cloud gate hook failed to close", var3);
      }

      if (var0.world.isEmptyBlock(var0.pos)) {
         var0.world.setBlockAndUpdate(var0.pos, ((Gate.CloudPane)PANE.get()).defaultBlockState());
      }

      if (var0.partner.isEmptyBlock(var0.partnerPos)) {
         var0.partner.setBlockAndUpdate(var0.partnerPos, ((Gate.CloudPane)PANE.get()).defaultBlockState());
      }

      LOG.info(
         "ANGEL_GATE closed cause={} source={} restored={} partnerRestored={}",
         new Object[]{
            var1, var0.pos, var0.world.getBlockState(var0.pos).is((Block)PANE.get()), var0.partner.getBlockState(var0.partnerPos).is((Block)PANE.get())
         }
      );
   }

   static void stop() {
      CeGatePrewarm.stop();
      for (Gate.Opening var1 : OPEN.values()) {
         close(var1, "shutdown");
      }

      OPEN.clear();
      ABOVE_TEST_PANE.clear();
   }

   public static final class CloudPane extends Block implements EntityBlock {
      CloudPane(Properties var1) {
         super(var1);
      }

      public BlockEntity newBlockEntity(BlockPos var1, BlockState var2) {
         return new Gate.PaneEntity(var1, var2);
      }

      public RenderShape getRenderShape(BlockState var1) {
         return RenderShape.INVISIBLE;
      }

      public VoxelShape getShape(BlockState var1, BlockGetter var2, BlockPos var3, CollisionContext var4) {
         if (var4 instanceof EntityCollisionContext var6 && var6.getEntity() instanceof Player var5 && Gate.angel(var5)) {
            return Gate.PANE_SHAPE;
         }

         return Shapes.empty();
      }

      public VoxelShape getCollisionShape(BlockState var1, BlockGetter var2, BlockPos var3, CollisionContext var4) {
         return Shapes.empty();
      }

      public void playerDestroy(Level var1, Player var2, BlockPos var3, BlockState var4, BlockEntity var5, ItemStack var6) {
         super.playerDestroy(var1, var2, var3, var4, var5, var6);
         if (var1 instanceof ServerLevel var7 && var2 instanceof ServerPlayer var8) {
            Gate.opened(var7, var3, var8);
         }
      }
   }

   static record Opening(ServerLevel world, BlockPos pos, ServerLevel partner, BlockPos partnerPos, Runnable closeHole, UUID owner, long expiry) {
   }

   public static final class PaneEntity extends BlockEntity {
      PaneEntity(BlockPos var1, BlockState var2) {
         super((BlockEntityType)Gate.PANE_ENTITY.get(), var1, var2);
      }
   }
}

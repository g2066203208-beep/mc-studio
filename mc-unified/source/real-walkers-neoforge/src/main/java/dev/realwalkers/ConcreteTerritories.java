package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

final class ConcreteTerritories {
   static final List<String> IDS = List.of(
      "starter", "wayfarer", "magenta", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black", "white"
   );
   static final List<String> COLORS = List.of(
      "light_blue", "orange", "magenta", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black", "white"
   );
   static String color(String var0) {
      int var1 = IDS.indexOf(var0);
      return var1 < 0 ? "" : COLORS.get(var1);
   }

   static void create(ServerLevel var0, SettlementMap var1, ChunkPos var2, Direction var3, BlockPos var4) {
      Direction var6 = var3.getClockWise();

      for (int var7 = 0; var7 < IDS.size(); var7++) {
         String var8 = IDS.get(var7);
         int var9 = var7 % 4;
         int var10 = var7 / 4;
         ChunkPos var11 = new ChunkPos(
            var2.x + 4 * (var9 * var3.getStepX() + var10 * var6.getStepX()), var2.z + 4 * (var9 * var3.getStepZ() + var10 * var6.getStepZ())
         );
         if (var7 >= 2) {
            for (int var12 = -1; var12 <= 1; var12++) {
               for (int var13 = -1; var13 <= 1; var13++) {
                  ChunkPos var14 = new ChunkPos(var11.x + var13, var11.z + var12);
                  if (!var1.addTownChunk(var8, var14)) {
                     throw new IllegalStateException("Concrete camp coordinates overlap");
                  }
               }
            }

            var1.flagShelter(var8, true);
         }

      }
      survivalCamp(var0, var4);
      LogUtils.getLogger().info("[Godone settlements] factions={} starter camp at {}", IDS.size(), var4);
   }

   private static void survivalCamp(ServerLevel var0, BlockPos var1) {
      BlockPos var2 = placeNear(var0, var1, Blocks.CHEST, 0, 4);
      if (var2 != null && var0.getBlockEntity(var2) instanceof ChestBlockEntity var3) {
         ItemStack[] var9 = new ItemStack[]{
            new ItemStack(Items.BREAD, 12),
            new ItemStack(Items.OAK_LOG, 16),
            new ItemStack(Items.OAK_SAPLING, 6),
            new ItemStack(Items.DIRT, 24),
            new ItemStack(Items.WHEAT_SEEDS, 16),
            new ItemStack(Items.POTATO, 8),
            new ItemStack(Items.WATER_BUCKET),
            new ItemStack(Items.LAVA_BUCKET),
            new ItemStack(Items.COBBLESTONE, 24),
            new ItemStack(Items.TORCH, 12),
            new ItemStack(Items.WHITE_BED)
         };

         for (int var5 = 0; var5 < var9.length; var5++) {
            var3.setItem(var5, var9[var5]);
         }

         var3.setChanged();
      }

      placeNear(var0, var1, Blocks.CRAFTING_TABLE, -2, 4);
      placeNear(var0, var1, Blocks.FURNACE, -3, 4);
      BlockPos var8 = var1.offset(-6, 0, 5);
      boolean var10 = true;

      for (int var11 = 0; var11 < 3; var11++) {
         for (int var6 = 0; var6 < 4; var6++) {
            BlockPos var7 = var8.offset(var6, 0, var11);
            var10 &= var0.isEmptyBlock(var7) && var0.isEmptyBlock(var7.above()) && (var0.getBlockState(var7.below()).is(Blocks.GRASS_BLOCK)
               ||var0.getBlockState(var7.below()).is(Blocks.DIRT)
               ||var0.getBlockState(var7.below()).is(Blocks.LIGHT_BLUE_CONCRETE));
         }
      }

      if (var10) {
         for (int var12 = 0; var12 < 3; var12++) {
            for (int var13 = 0; var13 < 4; var13++) {
               BlockPos var14 = var8.offset(var13, 0, var12);
               if (var13 == 1 && var12 == 1) {
                  var0.setBlockAndUpdate(var14, Blocks.WATER.defaultBlockState());
               } else {
                  var0.setBlockAndUpdate(var14, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
                  var0.setBlockAndUpdate(var14.above(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
               }
            }
         }
      }
   }

   private static BlockPos placeNear(ServerLevel var0, BlockPos var1, Block var2, int var3, int var4) {
      for (int var5 = 0; var5 < 5; var5++) {
         BlockPos var6 = var1.offset(var3, 0, var4 + var5);
         if (var0.isEmptyBlock(var6)
            && var0.isEmptyBlock(var6.above())
            && var0.getBlockState(var6.below()).is(Blocks.LIGHT_BLUE_CONCRETE)
            && var0.setBlockAndUpdate(var6, var2.defaultBlockState())) {
            return var6;
         }
      }

      return null;
   }
}

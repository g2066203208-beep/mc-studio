package dev.realwalkers;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone;

@EventBusSubscriber(
   modid = "realwalkers"
)
public final class RobotGrid {
   private static final String KEY = "realwalkers_robot_surface_v2";

   private static CompoundTag data(Player var0) {
      return var0.getPersistentData().getCompound("realwalkers_robot_surface_v2");
   }

   @SubscribeEvent
   public static void onClone(Clone var0) {
      if (var0.getOriginal().getPersistentData().contains("realwalkers_robot_surface_v2")) {
         var0.getEntity().getPersistentData().put("realwalkers_robot_surface_v2", data(var0.getOriginal()).copy());
      }
   }

   @SubscribeEvent
   public static void register(RegisterCommandsEvent var0) {
      LiteralArgumentBuilder var1 = (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("robotgrid").requires(var0x -> var0x.hasPermission(2)))
         .executes(var0x -> open(((CommandSourceStack)var0x.getSource()).getPlayerOrException(), RobotGrid.Part.TORSO, RobotGrid.Face.FRONT));

      for (RobotGrid.Part var5 : RobotGrid.Part.values()) {
         LiteralArgumentBuilder var6 = (LiteralArgumentBuilder)Commands.literal(var5.name().toLowerCase(Locale.ROOT))
            .executes(var1x -> open(((CommandSourceStack)var1x.getSource()).getPlayerOrException(), var5, RobotGrid.Face.FRONT));

         for (RobotGrid.Face var10 : RobotGrid.Face.values()) {
            var6.then(
               Commands.literal(var10.name().toLowerCase(Locale.ROOT))
                  .executes(var2 -> open(((CommandSourceStack)var2.getSource()).getPlayerOrException(), var5, var10))
            );
         }

         var1.then(var6);
      }

      var0.getDispatcher().register(var1);
   }

   private static int open(ServerPlayer var0, RobotGrid.Part var1, RobotGrid.Face var2) {
      RobotGrid.Surface var3 = var1.surface(var2);
      var0.openMenu(
         new SimpleMenuProvider(
            (var2x, var3x, var4) -> new RobotGrid.Editor(var2x, var3x, var1, var2),
            Component.literal(var1.title + " · " + var2.label + " · " + var3.columns() + "×" + var3.rows())
         )
      );
      return 1;
   }

   public static void main(String[] var0) {
      int var1 = 0;

      for (RobotGrid.Part var5 : RobotGrid.Part.values()) {
         CompoundTag var6 = new CompoundTag();

         for (RobotGrid.Face var10 : RobotGrid.Face.values()) {
            RobotGrid.Surface var11 = var5.surface(var10);
            RobotGrid.Module[] var12 = var5.load(var6, var10);
            require(var12.length == var11.cells());
            require(Arrays.asList(var5.options(var10, 0)).contains(RobotGrid.Module.ANDESITE));

            for (int var13 = 0; var13 < var12.length; var13++) {
               var12[var13] = var5.options(var10, var13)[var5.options(var10, var13).length - 1];
            }

            var5.save(var6, var10, var12);
            require(Arrays.equals((Object[])var12, (Object[])var5.load(var6, var10)));
            var1 += var12.length;
         }

         require(var6.getAllKeys().size() == 6);
      }

      for (RobotGrid.Face var17 : RobotGrid.Face.values()) {
         require(RobotGrid.Part.HEAD.surface(var17).cells() == 4);
      }

      require(RobotGrid.Part.TORSO.surface(RobotGrid.Face.FRONT).cells() == 6);
      require(RobotGrid.Part.LEFT_LEG.surface(RobotGrid.Face.BOTTOM).cells() == 1);
      require(RobotGrid.Part.TORSO.load(new CompoundTag(), RobotGrid.Face.FRONT)[0] == RobotGrid.Module.CORE);
      require(var1 == 102);
      System.out.println("RobotGrid: 6 body parts, 36 surfaces, 102 independent cells, per-face storage: PASS");
   }

   private static void require(boolean var0) {
      if (!var0) {
         throw new AssertionError();
      }
   }

   static final class Editor extends ChestMenu {
      final RobotGrid.Part part;
      final RobotGrid.Face face;
      final RobotGrid.Surface size;
      final RobotGrid.Module[] state;
      final SimpleContainer icons;

      Editor(int var1, Inventory var2, RobotGrid.Part var3, RobotGrid.Face var4) {
         this(var1, var2, var3, var4, var3.surface(var4), new SimpleContainer(36));
      }

      private Editor(int var1, Inventory var2, RobotGrid.Part var3, RobotGrid.Face var4, RobotGrid.Surface var5, SimpleContainer var6) {
         super(MenuType.GENERIC_9x4, var1, var2, var6, 4);
         this.part = var3;
         this.face = var4;
         this.size = var5;
         this.icons = var6;
         this.state = var3.load(RobotGrid.data(var2.player), var4);

         for (RobotGrid.Face var10 : RobotGrid.Face.values()) {
            ItemStack var11 = new ItemStack(var10 == var4 ? Items.LIME_STAINED_GLASS_PANE : Items.COMPASS);
            var11.set(DataComponents.CUSTOM_NAME, Component.literal(var10.label));
            var6.setItem(27 + var10.ordinal(), var11);
         }

         for (int var12 = 0; var12 < this.state.length; var12++) {
            this.draw(var12);
         }
      }

      private void draw(int var1) {
         this.icons.setItem(var1 / this.size.columns() * 9 + var1 % this.size.columns(), this.state[var1].icon());
      }

      public void clicked(int var1, int var2, ClickType var3, Player var4) {
         if (!(var4 instanceof ServerPlayer var5) || !var4.hasPermissions(2) || var3 != ClickType.PICKUP) {
            return;
         }

         if (var1 >= 27 && var1 < 27 + RobotGrid.Face.values().length) {
            RobotGrid.Face var10 = RobotGrid.Face.values()[var1 - 27];
            if (var10 != this.face) {
               var5.server.execute(() -> {
                  if (var5.containerMenu == this) {
                     RobotGrid.open(var5, this.part, var10);
                  }
               });
            }
         } else if (var1 >= 0 && var1 < 9 * this.size.rows() && var1 % 9 < this.size.columns()) {
            int var6 = var1 / 9 * this.size.columns() + var1 % 9;
            RobotGrid.Module[] var7 = this.part.options(this.face, var6);
            int var8 = Arrays.asList(var7).indexOf(this.state[var6]);
            this.state[var6] = var7[Math.floorMod(var8 + (var2 == 1 ? -1 : 1), var7.length)];
            CompoundTag var9 = RobotGrid.data(var4);
            this.part.save(var9, this.face, this.state);
            var4.getPersistentData().put("realwalkers_robot_surface_v2", var9);
            this.draw(var6);
            this.broadcastChanges();
         }
      }

      public ItemStack quickMoveStack(Player var1, int var2) {
         return ItemStack.EMPTY;
      }
   }

   static enum Face {
      FRONT("正面"),
      BACK("背面"),
      LEFT("左面"),
      RIGHT("右面"),
      TOP("顶面"),
      BOTTOM("底面");

      final String label;

      private Face(String nullxx) {
         this.label = nullxx;
      }
   }

   static enum Module {
      EMPTY("空格"),
      ANDESITE("安山模块壳"),
      BRASS("黄铜模块壳"),
      COPPER("铜模块壳"),
      TRAIN("列车模块壳"),
      CORE("机载动力核心"),
      SENSOR("感应器模块"),
      TOOL("工具接口"),
      SHOULDER("肩部扩展支架"),
      BACK("背部挂架"),
      WALK("步行模块"),
      WHEEL("车轮模块"),
      EYE("眼睛模块"),
      MOUTH("嘴部模块");

      final String title;

      private Module(String nullxx) {
         this.title = nullxx;
      }

      ItemStack icon() {
         ItemStack var1 = new ItemStack(switch (this) {
            case EMPTY -> Items.GRAY_STAINED_GLASS_PANE;
            case ANDESITE -> Items.POLISHED_ANDESITE;
            case BRASS -> Items.GOLD_INGOT;
            case COPPER -> Items.COPPER_INGOT;
            case TRAIN -> Items.MINECART;
            case CORE -> Items.FURNACE;
            case SENSOR -> Items.SPYGLASS;
            case TOOL -> Items.IRON_PICKAXE;
            case SHOULDER -> Items.IRON_BARS;
            case BACK -> Items.CHEST;
            case WALK -> Items.LEATHER_BOOTS;
            case WHEEL -> Items.BLACK_CONCRETE;
            case EYE -> Items.ENDER_EYE;
            case MOUTH -> Items.REDSTONE;
         });
         var1.set(DataComponents.CUSTOM_NAME, Component.literal(this.title));
         return var1;
      }
   }

   static enum Part {
      HEAD("头部", 8, 8, 8),
      LEFT_ARM("左臂", 4, 12, 4),
      RIGHT_ARM("右臂", 4, 12, 4),
      TORSO("躯干", 8, 12, 4),
      LEFT_LEG("左腿", 4, 12, 4),
      RIGHT_LEG("右腿", 4, 12, 4);

      final String title;
      final int width;
      final int height;
      final int depth;

      private Part(String nullxx, int nullxxx, int nullxxxx, int nullxxxxx) {
         this.title = nullxx;
         this.width = nullxxx;
         this.height = nullxxxx;
         this.depth = nullxxxxx;
      }

      RobotGrid.Surface surface(RobotGrid.Face var1) {
         return switch (var1) {
            case FRONT, BACK -> new RobotGrid.Surface(this.width, this.height);
            case LEFT, RIGHT -> new RobotGrid.Surface(this.depth, this.height);
            case TOP, BOTTOM -> new RobotGrid.Surface(this.width, this.depth);
         };
      }

      RobotGrid.Module[] options(RobotGrid.Face var1, int var2) {
         RobotGrid.Module var3 = switch (this) {
            case HEAD -> var1 == RobotGrid.Face.FRONT ? (var2 < 2 ? RobotGrid.Module.EYE : RobotGrid.Module.MOUTH) : RobotGrid.Module.SENSOR;
            case LEFT_ARM, RIGHT_ARM -> RobotGrid.Module.TOOL;
            case TORSO -> {
               switch (var1) {
                  case FRONT:
                     yield var2 == 0 ? RobotGrid.Module.CORE : RobotGrid.Module.EMPTY;
                  case BACK:
                     yield RobotGrid.Module.BACK;
                  case LEFT:
                  case RIGHT:
                  case TOP:
                     yield RobotGrid.Module.SHOULDER;
                  case BOTTOM:
                     yield RobotGrid.Module.EMPTY;
                  default:
                     throw new MatchException(null, null);
               }
            }
            case LEFT_LEG, RIGHT_LEG -> var1 == RobotGrid.Face.BOTTOM ? RobotGrid.Module.WHEEL : RobotGrid.Module.WALK;
         };
         RobotGrid.Module[] var4 = new RobotGrid.Module[]{
            RobotGrid.Module.ANDESITE, RobotGrid.Module.BRASS, RobotGrid.Module.COPPER, RobotGrid.Module.TRAIN, RobotGrid.Module.EMPTY
         };
         if (var3 == RobotGrid.Module.EMPTY) {
            return var4;
         } else {
            RobotGrid.Module[] var5 = Arrays.copyOf(var4, var4.length + 1);
            var5[var4.length] = var3;
            return var5;
         }
      }

      RobotGrid.Module[] load(CompoundTag var1, RobotGrid.Face var2) {
         int[] var3 = var1.getIntArray(this.name() + "_" + var2.name());
         RobotGrid.Module[] var4 = new RobotGrid.Module[this.surface(var2).cells()];

         for (int var5 = 0; var5 < var4.length; var5++) {
            RobotGrid.Module[] var6 = this.options(var2, var5);
            int var7 = var3.length == var4.length ? var3[var5] : -1;
            var4[var5] = Arrays.stream(var6)
               .filter(var1x -> var1x.ordinal() == var7)
               .findFirst()
               .orElse(this == TORSO && var2 == RobotGrid.Face.FRONT && var5 == 0 ? RobotGrid.Module.CORE : var6[0]);
         }

         return var4;
      }

      void save(CompoundTag var1, RobotGrid.Face var2, RobotGrid.Module[] var3) {
         var1.putIntArray(this.name() + "_" + var2.name(), Arrays.stream(var3).mapToInt(Enum::ordinal).toArray());
      }
   }

   static record Surface(int width, int height) {
      static final int PIXELS = 4;

      int columns() {
         return (this.width + 4 - 1) / 4;
      }

      int rows() {
         return (this.height + 4 - 1) / 4;
      }

      int cells() {
         return this.columns() * this.rows();
      }
   }
}

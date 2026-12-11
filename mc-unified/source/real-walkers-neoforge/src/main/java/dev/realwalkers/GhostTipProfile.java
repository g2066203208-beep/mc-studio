package dev.realwalkers;

import java.util.SplittableRandom;

final class GhostTipProfile {
   static int[][] cut(int var0, int var1) {
      SplittableRandom var2 = new SplittableRandom(8312142774608514964L ^ (long)var1 * -7046029254386353131L);
      int[][] var3 = new int[4][var0];
      int var4 = var2.nextBoolean() ? 0 : var0 - 1;
      int var5 = var2.nextBoolean() ? 0 : 3;
      int var6 = var4 == 0 ? 1 : -1;
      int var7 = var5 == 0 ? 1 : -1;
      var3[var5][var4] = var2.nextInt(2, 4);
      var3[var5 + var7][var4] = var2.nextInt(1, var3[var5][var4]);
      var3[var5][var4 + var6] = 1 + var2.nextInt(2);
      if (var2.nextBoolean()) {
         var3[3 - var5][var0 - 1 - var4] = 1 + var2.nextInt(2);
         var3[3 - var5 - var7][var0 - 1 - var4] = 1;
      }

      return var3;
   }
}

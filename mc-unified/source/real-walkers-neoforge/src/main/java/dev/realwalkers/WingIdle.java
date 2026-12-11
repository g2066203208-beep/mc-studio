package dev.realwalkers;

final class WingIdle {
   private WingIdle() {
   }

   static float weight(boolean var0, float var1, float var2) {
      if (!var0) {
         return 0.0F;
      } else {
         float var3 = Math.max(0.0F, Math.min(1.0F, (var1 - 0.028F) / 0.14F));
         return (1.0F - var3 * var3 * (3.0F - 2.0F * var3)) * (1.0F - Math.max(0.0F, Math.min(1.0F, var2)));
      }
   }

   static float phase(float var0, int var1) {
      return var0 * 0.088F + (float)Math.floorMod(var1, 19) * 0.29F;
   }

   private static float wave(float var0, int var1, boolean var2) {
      return var0 - (float)(var1 / 2) * 0.34F - (var2 ? 0.0F : 0.62F);
   }

   private static float side(int var0) {
      return (var0 & 1) == 0 ? -1.0F : 1.0F;
   }

   static float sweep(float var0, float var1, int var2, boolean var3) {
      return side(var2) * var1 * (var3 ? 0.112F : 0.054F) * (float)Math.sin((double)wave(var0, var2, var3));
   }

   static float lift(float var0, float var1, int var2, boolean var3) {
      return side(var2) * var1 * (var3 ? 0.064F : 0.046F) * (float)Math.cos((double)(wave(var0, var2, var3) - 0.31F));
   }
}

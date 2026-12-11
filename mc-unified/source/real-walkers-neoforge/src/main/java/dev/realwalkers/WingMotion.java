package dev.realwalkers;

final class WingMotion {
   float stride;
   float crouch;
   float strike;
   float airborne;
   float turn;
   private float last = Float.NaN;
   private float previousYaw = Float.NaN;

   void update(float var1, float var2, boolean var3, float var4, boolean var5, float var6) {
      float var7 = Float.isNaN(this.last) ? 1.0F : Math.clamp(var1 - this.last, 0.0F, 2.0F);
      if (!(var7 <= 0.0F)) {
         this.last = var1;
         float var8 = Float.isNaN(this.previousYaw) ? 0.0F : wrap(var6 - this.previousYaw) / var7;
         this.previousYaw = var6;
         this.stride = approach(this.stride, Math.clamp(var2 * 2.4F, 0.0F, 1.0F), var7 * 0.24F);
         this.crouch = approach(this.crouch, var3 ? 1.0F : 0.0F, var7 * 0.2F);
         this.strike = approach(this.strike, var4, var7 * (var4 > this.strike ? 0.46F : 0.17F));
         this.airborne = approach(this.airborne, var5 ? 1.0F : 0.0F, var7 * (var5 ? 0.43F : 0.25F));
         this.turn = approach(this.turn, Math.clamp(var8 / 18.0F, -1.0F, 1.0F), var7 * 0.31F);
      }
   }

   private static float approach(float var0, float var1, float var2) {
      return var0 + Math.clamp(var1 - var0, -var2, var2);
   }

   private static float wrap(float var0) {
      return (var0 + 180.0F) % 360.0F < 0.0F ? (var0 + 180.0F) % 360.0F + 180.0F : (var0 + 180.0F) % 360.0F - 180.0F;
   }

   static float side(int var0) {
      return var0 != 0 && var0 != 3 && var0 != 4 ? 1.0F : -1.0F;
   }

   private float still(float var1) {
      return (1.0F - var1) * (1.0F - this.stride) * (1.0F - this.crouch) * (1.0F - this.strike) * (1.0F - this.airborne);
   }

   float sweep(float var1, float var2, float var3, int var4, boolean var5) {
      float var6 = side(var4);
      float var7 = var5 ? 0.0F : 0.6F;
      float var8 = var1 - (float)(var4 / 2) * 0.34F - var7;
      float var9 = (float)Math.sin((double)(var2 * 1.18F - var7) + (var6 < 0.0F ? 0.0 : Math.PI));
      float var10 = 1.0F - var3;
      return var6
            * (
               0.112F * this.still(var3) * (float)Math.sin((double)var8)
                  + var10
                     * (
                        this.stride * (var5 ? 0.175F : 0.102F) * var9
                           + this.crouch * (var5 ? 0.1F : 0.065F) * (float)Math.sin((double)(var8 * 0.74F))
                           + this.airborne * (var5 ? 0.22F : 0.15F)
                           - this.strike * (var5 ? 0.18F : 0.1F)
                     )
            )
         + this.turn * (var5 ? 0.105F : 0.146F) * (1.0F - 0.5F * var3);
   }

   float lift(float var1, float var2, float var3, int var4, boolean var5) {
      float var6 = side(var4);
      float var7 = var5 ? 0.0F : 0.63F;
      float var8 = var1 - (float)(var4 / 2) * 0.34F - var7;
      float var9 = (float)Math.cos((double)(var2 * 1.18F - var7) + (var6 < 0.0F ? 0.0 : Math.PI));
      return var6
            * (
               0.064F * this.still(var3) * (float)Math.cos((double)(var8 - 0.31F))
                  + (1.0F - var3)
                     * (
                        this.stride * (var5 ? 0.125F : 0.085F) * var9
                           - this.crouch * (var5 ? 0.127F : 0.074F)
                           + this.airborne * (var5 ? 0.156F : 0.132F)
                           + this.strike * (var5 ? 0.112F : 0.048F)
                     )
            )
         - this.turn * (var5 ? 0.064F : 0.087F);
   }

   float backClearance(float var1) {
      return 0.09F + 0.06F * this.stride + 0.07F * this.crouch + 0.16F * this.strike + 0.055F * this.airborne + 0.06F * var1;
   }

   float outwardClearance() {
      return 0.04F + 0.044F * this.strike + 0.024F * this.crouch;
   }
}

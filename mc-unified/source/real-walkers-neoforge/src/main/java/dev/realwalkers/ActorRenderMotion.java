package dev.realwalkers;

final class ActorRenderMotion {
   static ActorRenderMotion.Pose sample(double var0, double var2, int var4, int var5, double var6) {
      int var8 = var4 >>> 8;
      int var9 = var4 & 0xFF;
      double var10 = Math.sqrt(var0 * var0 + var2 * var2);
      double var12 = (var6 % 8192.0 + (double)var9 * 0.62) * 0.49;
      if (var10 > 0.01) {
         double var31 = Math.max(20.0, var10 / (var8 == 6 ? 0.104 : 0.078));
         double var32 = 6.0;
         double var33 = 2.0 * (var31 + var32);
         double var20 = (var6 + (double)var9 * 0.773) % var33;
         boolean var22 = var20 < var31 + var32;
         double var23 = var22 ? var20 : var20 - var31 - var32;
         double var25 = Math.min(1.0, Math.max(0.0, var23 / var31));
         double var27 = Math.atan2(var0, var2);
         if (var23 >= var31) {
            double var29 = (var23 - var31) / var32;
            var29 = var29 * var29 * (3.0 - 2.0 * var29);
            var27 += (var22 ? var29 : 1.0 + var29) * Math.PI;
         } else if (!var22) {
            var27 += Math.PI;
         }

         float var35 = var25 > 0.0 && var25 < 1.0 ? (float)(0.48 * Math.sin(var12)) : 0.0F;
         float var30 = (float)(0.035 * (double)Math.abs(var35));
         return new ActorRenderMotion.Pose((float)(var22 ? var25 : 1.0 - var25), (float)var27, var35, -var35 * 0.83F, var35 * 0.83F, var30);
      } else {
         float var14 = (float)((double)var9 / 256.0 * (Math.PI * 2));
         float var15 = (float)Math.sin((var6 % 8192.0 + (double)var9) * 0.13);
         float var16 = 0.0F;
         float var17 = 0.0F;
         switch (var8) {
            case 1:
               var16 = -0.45F + var15 * 0.22F;
               var17 = -0.53F + var15 * 0.23F;
               break;
            case 2:
               var16 = -0.34F;
               var17 = -0.7F + var15 * 0.27F;
               break;
            case 3:
               float var18 = (float)((var6 + (double)var9) % 82.0);
               var17 = var18 < 25.0F ? -0.88F * (float)Math.sin(Math.PI * (double)var18 / 25.0) : 0.0F;
               break;
            case 4:
               var16 = -0.38F;
               var17 = -0.54F + var15 * 0.31F;
               break;
            case 5:
               var14 += var15 * 0.27F;
               break;
            default:
               var14 += var15 * 0.09F;
         }

         return new ActorRenderMotion.Pose(0.0F, var14, 0.0F, var16, var17, 0.0F);
      }
   }

   private ActorRenderMotion() {
   }

   static record Pose(float fraction, float yaw, float stride, float left, float right, float bob) {
   }
}

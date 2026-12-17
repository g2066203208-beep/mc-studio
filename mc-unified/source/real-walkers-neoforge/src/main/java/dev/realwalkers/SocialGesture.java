package dev.realwalkers;

import java.util.UUID;

enum SocialGesture {
   NONE(null, 0),
   WAVE("33b912f8-0aa0-45e6-a2d4-9b5677e6f35c", 51),
   POINT("931b2bda-a25e-4e55-957a-88c46f5e9a7b", 84),
   CLAP("96506a5e-a69c-4a18-9add-d43dfd272fa6", 47),
   HERE("3045b335-12ca-4ddb-aca5-0aef450a5e4c", 79),
   PRAY(null, 54),
   EAT(null, 32),
   WALL_REST(null, 100);

   final UUID id;
   final int ticks;

   private SocialGesture(String nullxx, int nullxxx) {
      this.id = nullxx == null ? null : UUID.fromString(nullxx);
      this.ticks = nullxxx;
   }

   static SocialGesture byCode(int var0) {
      SocialGesture[] var1 = values();
      return var0 > 0 && var0 < var1.length ? var1[var0] : NONE;
   }
}

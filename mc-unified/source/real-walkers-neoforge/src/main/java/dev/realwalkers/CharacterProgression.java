package dev.realwalkers;

final class CharacterProgression {
   static final int MAX = 6;
   static final int INTRO = 1;
   static final int ANGEL_INTRO = 2;

   static int starting(boolean var0) {
      return var0 ? 2 : 1;
   }

   static int clamp(int var0) {
      return Math.max(1, Math.min(6, var0));
   }

   private CharacterProgression() {
   }
}

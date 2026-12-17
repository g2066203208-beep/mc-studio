package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.neoforged.fml.ModList;

final class GreetingClient {
   private static final boolean TRACE = Boolean.getBoolean("realwalkers.greetingTrace");
   private static boolean attempted;
   private static boolean failed;
   private static Method lookup;
   private static Method getData;
   private static Method play;
   private static Method stop;
   private static Method getPlayer;
   private static Method tick;
   private static Method getTick;
   private static Method isRunning;
   private long playing;
   private long missingAt;
   private SocialGesture playingGesture = SocialGesture.NONE;
   private boolean nativeActive;
   private SocialGesture seatedFallback=SocialGesture.NONE;
   private int seatedAge;
   private boolean eatingRight,eatingSeated;
   private Object applier;
   private static Constructor<?> nativeApplier;
   private static Method setDelta;
   private static Method updatePart;
   private int lastPoseAge = -1;

   boolean nativeActive() {
      return this.nativeActive || this.seatedFallback!=SocialGesture.NONE;
   }

   private static boolean readyFor(WalkerPlayerView var0) {
      if (failed) {
         return false;
      } else {
         if (!attempted) {
            attempted = true;
            if (!ModList.get().isLoaded("emotecraft")) {
               failed = true;
               return false;
            }

            try {
               ClassLoader var1 = GreetingClient.class.getClassLoader();
               Class var2 = Class.forName("io.github.kosmx.emotes.main.EmoteHolder", false, var1);
               Class var3 = Class.forName("dev.kosmx.playerAnim.core.data.KeyframeAnimation", false, var1);
               Class var4 = Class.forName("io.github.kosmx.emotes.executor.emotePlayer.IEmotePlayerEntity", false, var1);
               Class var5 = Class.forName("io.github.kosmx.emotes.executor.emotePlayer.IEmotePlayer", false, var1);
               lookup = var2.getMethod("getEmoteFromUuid", UUID.class);
               getData = var2.getMethod("getEmote");
               play = var4.getMethod("emotecraft$playEmote", var3, int.class, boolean.class);
               stop = var4.getMethod("stopEmote");
               getPlayer = var4.getMethod("emotecraft$getEmote");
               tick = var5.getMethod("tick");
               getTick = var5.getMethod("getTick");
               isRunning = var5.getMethod("isRunning");
               Class var6 = Class.forName("dev.kosmx.playerAnim.impl.animation.AnimationApplier", false, var1);
               Class var7 = Class.forName("dev.kosmx.playerAnim.api.layered.IAnimation", false, var1);
               nativeApplier = var6.getConstructor(var7);
               setDelta = var6.getMethod("setTickDelta", float.class);
               updatePart = var6.getMethod("updatePart", String.class, ModelPart.class);
               if (!var4.isInstance(var0)) {
                  throw new IllegalStateException("Native Emotecraft player layer not attached");
               }
            } catch (RuntimeException | LinkageError | ReflectiveOperationException var8) {
               disable(var8);
            }
         }

         return !failed;
      }
   }

   void update(WalkerPlayerView var1, Walker var2) {
      this.nativeActive = false;
      long var3 = var2.greetingWaveAt();
      SocialGesture var5 = var2.greetingGesture();
      this.seatedFallback=SocialGesture.NONE;
      if(var1.isUsingItem()&&!var1.getUseItem().isEmpty()&&
         var1.getUseItem().getUseAnimation()==net.minecraft.world.item.UseAnim.EAT){
         this.seatedFallback=SocialGesture.EAT;
         this.seatedAge=var1.getTicksUsingItem();
         var primary=var2.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT;
         this.eatingRight=var1.getUsedItemHand()==net.minecraft.world.InteractionHand.MAIN_HAND?primary:!primary;
         this.eatingSeated=var2.isPassenger();
         return;
      }
      long age=var2.level().getGameTime()-var3;
      if((var5==SocialGesture.PRAY||var5==SocialGesture.WALL_REST)&&var3!=0&&age>=0&&age<var5.ticks){
         this.seatedFallback=var5;this.seatedAge=(int)age;return;
      }
      if(var2.isPassenger() && var3!=0 && age>=0 && age<Math.min(var5.ticks,38)
          && (var5==SocialGesture.WAVE||var5==SocialGesture.CLAP)){
         this.seatedFallback=var5;this.seatedAge=(int)age;
      }
      if ((var3 != 0L || this.playing != 0L) && readyFor(var1)) {
         try {
            long var6 = var2.level().getGameTime() - var3;
            if (var3 == 0L || var5 == SocialGesture.NONE || var6 >= (long)var5.ticks) {
               if (this.playing != 0L) {
                  stop.invoke(var1);
                  if (TRACE) {
                     LogUtils.getLogger().info("[Real Walkers Greeting Client] STOP uuid={}", var2.getUUID());
                  }
               }

               this.applier = null;
               this.playing = 0L;
               return;
            }

            if (var6 < 0L) {
               return;
            }

            if (this.playing != var3 || this.playingGesture != var5) {
               if (this.missingAt == var3) {
                  return;
               }

               Object var8 = lookup.invoke(null, var5.id);
               if (var8 == null) {
                  if (this.playing != 0L) {
                     stop.invoke(var1);
                  }

                  this.playing = 0L;
                  this.applier = null;
                  this.missingAt = var3;
                  LogUtils.getLogger().warn("[Real Walkers Greeting Client] Native emote {} missing; no substitute", var5.id);
                  return;
               }

               Object var9 = getData.invoke(var8);
               play.invoke(var1, var9, (int)var6, false);
               Object var10 = getPlayer.invoke(var1);
               if (var10 == null) {
                  disable(new IllegalStateException("Emotecraft did not create native player"));
                  return;
               }

               this.playing = var3;
               this.playingGesture = var5;
               this.lastPoseAge = -1;
               this.applier = nativeApplier.newInstance(var10);
               if (TRACE) {
                  LogUtils.getLogger()
                     .info(
                        "[Real Walkers Greeting Client] NATIVE_START uuid={} emote={} class={} age={} running={}",
                        new Object[]{var2.getUUID(), var5.id, var10.getClass().getName(), var6, isRunning.invoke(var10)}
                     );
               }
            }

            Object var12 = getPlayer.invoke(var1);
            if (var12 != null) {
               for (int var13 = (Integer)getTick.invoke(var12); (long)var13 < var6; var13++) {
                  tick.invoke(var12);
               }

               this.nativeActive = (Boolean)isRunning.invoke(var12);
            }
         } catch (RuntimeException | LinkageError | ReflectiveOperationException var11) {
            disable(var11);
         }
      }
   }

   void apply(HumanoidModel<?> var1, float var2) {
      if(!this.nativeActive&&this.seatedFallback!=SocialGesture.NONE){
         if(this.seatedFallback==SocialGesture.EAT){
            if(this.eatingSeated){
               var1.rightLeg.xRot=var1.leftLeg.xRot=-1.41f;
               var1.rightLeg.yRot=.31f;var1.leftLeg.yRot=-.31f;
            }
            float time=this.seatedAge+var2;
            float blend=Math.max(0f,Math.min(1f,time/4f));
            var arm=this.eatingRight?var1.rightArm:var1.leftArm;
            var opposite=this.eatingRight?var1.leftArm:var1.rightArm;
            arm.xRot=(-1.50f+.13f*(float)Math.sin(time*.95f))*blend;
            arm.yRot=(this.eatingRight?.40f:-.40f)*blend;
            arm.zRot=(this.eatingRight?-.11f:.11f)*blend;
            opposite.xRot=-.26f*blend;
            var1.head.xRot=.16f*blend;
            return;
         }
         if(this.seatedFallback==SocialGesture.WALL_REST){
            float t=this.seatedAge+var2, b=Math.max(0,Math.min(1,Math.min(t/12,(100-t)/12)));
            b=b*b*(3-2*b);
            var1.body.xRot=-.13f*b;var1.body.yRot=.09f*b;
            var1.body.zRot=.06f*b;var1.head.xRot=.14f*b;var1.head.yRot=.13f*b;
            var1.leftLeg.xRot=-.65f*b;var1.leftLeg.yRot=.10f*b;var1.leftLeg.y-=1.1f*b;
            var1.rightLeg.xRot=.12f*b;var1.rightLeg.zRot=.09f*b;
            var1.leftArm.xRot=-.39f*b;var1.leftArm.zRot=-.19f*b;var1.leftArm.yRot=.08f*b;
            var1.rightArm.xRot=.11f*b;return;
         }
         if(this.seatedFallback==SocialGesture.PRAY){
            PrayerMotion.apply(var1,this.seatedAge+var2);
            return;
         }
         // Preserve the sitting silhouette even if Emotecraft is not installed.
         var1.rightLeg.xRot=var1.leftLeg.xRot=-1.41f;
         var1.rightLeg.yRot=.31f;var1.leftLeg.yRot=-.31f;
         float t=this.seatedAge+var2;
         float amount=Math.max(0f,Math.min(1f,Math.min(t/5f,(38f-t)/8f)));
         if(this.seatedFallback==SocialGesture.WAVE){
            var1.rightArm.xRot=-2.20f*amount;
            var1.rightArm.zRot=(-.23f+.21f*(float)Math.sin(t*.61f))*amount;
            var1.head.xRot+=.055f*amount;
         }else{
            float together=(.27f+.20f*(float)Math.cos(t*.64f))*amount;
            var1.rightArm.xRot=var1.leftArm.xRot=-1.30f*amount;
            var1.rightArm.yRot=-together;var1.leftArm.yRot=together;
            var1.head.xRot+=.075f*(float)Math.sin(t*.32f)*amount;
         }
         return;
      }
      if (this.nativeActive && this.applier != null) {
         try {
            setDelta.invoke(this.applier, var2);
            updatePart.invoke(this.applier, "head", var1.head);
            updatePart.invoke(this.applier, "leftArm", var1.leftArm);
            updatePart.invoke(this.applier, "rightArm", var1.rightArm);
            updatePart.invoke(this.applier, "leftLeg", var1.leftLeg);
            updatePart.invoke(this.applier, "rightLeg", var1.rightLeg);
            updatePart.invoke(this.applier, "torso", var1.body);
         } catch (RuntimeException | LinkageError | ReflectiveOperationException var4) {
            disable(var4);
         }
      }
   }

   void inspect(Walker var1, EntityModel<?> var2) {
      if (TRACE && this.nativeActive && var2 instanceof HumanoidModel var3) {
         int var4 = (int)(var1.level().getGameTime() - this.playing);
         if (var4 % 5 == 0 && var4 != this.lastPoseAge) {
            this.lastPoseAge = var4;
            LogUtils.getLogger()
               .info(
                  "[Real Walkers Greeting Client] NATIVE_DRAW uuid={} age={} rightArm=({},{},{}) leftArm=({},{},{})",
                  new Object[]{
                     var1.getUUID(), var4, var3.rightArm.xRot, var3.rightArm.yRot, var3.rightArm.zRot, var3.leftArm.xRot, var3.leftArm.yRot, var3.leftArm.zRot
                  }
               );
         }
      }
   }

   private static void disable(Throwable var0) {
      if (!failed) {
         LogUtils.getLogger().warn("[Real Walkers Greeting Client] Native Emotecraft unavailable; no substitute animation", var0);
      }

      failed = true;
   }
}

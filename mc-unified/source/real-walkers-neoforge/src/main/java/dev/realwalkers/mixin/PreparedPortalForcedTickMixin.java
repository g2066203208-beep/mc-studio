package dev.realwalkers.mixin;

import dev.cloudwindow.SceneClient;
import dev.cloudwindow.PortalCommitClientAccess;
import dev.cloudwindow.PortalLevelRendererQa;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen.Reason;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Minecraft.class})
abstract class PreparedPortalForcedTickMixin implements PortalCommitClientAccess {
   @Shadow private void updateLevelInEngines(ClientLevel level){throw new AssertionError();}
   @Override public void realwalkers$bindOccupiedPortalWorld(ClientLevel target){
      var mc=(Minecraft)(Object)this;
      mc.level=target;
      this.updateLevelInEngines(target);
   }

   @Mutable @Final @Shadow public LevelRenderer levelRenderer;
   @Override public void realwalkers$swapPortalViewRenderer(LevelRenderer renderer){
      this.levelRenderer=renderer;
   }


   @Redirect(method="updateLevelInEngines",at=@At(value="INVOKE",
      target="Lnet/minecraft/client/renderer/LevelRenderer;setLevel(Lnet/minecraft/client/multiplayer/ClientLevel;)V"),require=0)
   private void realwalkers$chooseRetainedRenderer(LevelRenderer current,ClientLevel target){
      PortalLevelRendererQa.installed();
      Minecraft mc=(Minecraft)(Object)this;
      LevelRenderer selected=PortalLevelRendererQa.transition(mc,current,target);
      if(SceneClient.isAdoptingPreparedLevel(target)&&target instanceof PreparedLevelRendererAccess access){
         // Chunk callbacks must address the exact renderer actually installed by
         // Minecraft. A rejected speculative renderer may already be closed.
         access.realwalkers$attachLiveRenderer(selected==null?current:selected);
      }
      if(selected==null)return;
      this.levelRenderer=selected;
      if(PortalLevelRendererQa.activeRenderer(selected)){
         mc.getEntityRenderDispatcher().setLevel(target);
      }else selected.setLevel(target);
   }

   @Unique
   private ClientLevel realwalkers$preparedTransition;

   @Shadow
   private void runTick(boolean var1) {
      throw new AssertionError();
   }

   @Inject(
      method = {"setLevel"},
      at = {@At("HEAD")},
      require = 0
   )
   private void realwalkers$beforeSetLevel(ClientLevel var1, Reason var2, CallbackInfo var3) {
      Minecraft var4 = (Minecraft)(Object)this;
      this.realwalkers$preparedTransition = SceneClient.hasPreparedPortalDestination(var4, var1) ? var1 : null;
   }

   @Inject(
      method = {"setLevel"},
      at = {@At("RETURN")},
      require = 0
   )
   private void realwalkers$afterSetLevel(ClientLevel var1, Reason var2, CallbackInfo var3) {
      this.realwalkers$preparedTransition = null;
   }

   @Redirect(
      method = {"updateScreenAndTick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/Minecraft;runTick(Z)V"
      ),
      require = 0
   )
   private void realwalkers$avoidPrematureFrame(Minecraft var1, boolean var2, Screen var3) {
      ClientLevel var4 = this.realwalkers$preparedTransition;
      this.realwalkers$preparedTransition = null;
      if (!var2 && var4 != null && var3 instanceof ReceivingLevelScreen && SceneClient.hasPreparedPortalDestination(var1, var4)) {
         SceneClient.logDeferredPortalScreen(var4);
      } else {
         this.runTick(var2);
      }
   }
}

package dev.realwalkers;

import bmc_re.better_mob_combat.api.MobAnimationAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers;

@EventBusSubscriber(
   modid = "realwalkers",
   bus = Bus.MOD,
   value = {Dist.CLIENT}
)
public final class WalkerClient {
   private static final boolean BMC_PRESENT = ModList.get().isLoaded("better_mob_combat_reimagined");

   private static boolean useNativeAttackPose(Walker npc) {
      return npc.isDuelVisual() && (!BMC_PRESENT || BmcPose.active(npc));
   }

   private static final class BmcPose {
      static boolean active(Walker npc) {
         return (Object) npc instanceof MobAnimationAccess access && access.bmc$isAttackAnimationActive();
      }
   }
   @SubscribeEvent
   static void register(RegisterRenderers var0) {
      var0.registerEntityRenderer(Walkers.TYPE.get(), WalkerClient.Renderer::new);
   }

   @SubscribeEvent
   static void addLayers(AddLayers var0) {
      for (Model var2 : var0.getSkins()) {
         if (var0.getSkin(var2) instanceof PlayerRenderer var3) {
            addNativeLayers(var3);
         }
      }
   }

   private static void addNativeLayers(PlayerRenderer var0) {
      var0.addLayer(new AngelWingsLayer(var0));
      var0.addLayer(new UndeadGuardLayer(var0));
      var0.addLayer(new LineageLayer<>(var0));
      var0.addLayer(new WhiteTowerArmorLayer<>(var0));
   }

   private static final class DuelRenderer extends MobRenderer<Walker, PlayerModel<Walker>> {
      DuelRenderer(Context var1, boolean var2) {
         super(var1, new PlayerModel(var1.bakeLayer(var2 ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), var2), 0.45F);
         this.addLayer(new ItemInHandLayer(this, var1.getItemInHandRenderer()));
         this.addLayer(new AngelWingsLayer(this));
         this.addLayer(new UndeadGuardLayer(this));
         this.addLayer(new LineageLayer<>(this));
         this.addLayer(new WhiteTowerArmorLayer<>(this));
         this.addLayer(
            new HumanoidArmorLayer(
               this,
               new HumanoidModel(var1.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
               new HumanoidModel(var1.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
               var1.getModelManager()
            )
         );
      }

      public ResourceLocation getTextureLocation(Walker var1) {
         return WalkerPlayerView.walkerSkin(var1).texture();
      }
   }

   /** The bed renderer has vanilla mattress offsets; a ground sleeper has none.
    *  Render the actual synced sleeper above its feet without moving the entity. */
   private static final class GroundRestRenderer extends MobRenderer<Walker, PlayerModel<Walker>> {
      GroundRestRenderer(Context context,boolean slim) {
         super(context,new PlayerModel<>(context.bakeLayer(slim?ModelLayers.PLAYER_SLIM:ModelLayers.PLAYER),slim),.18f);
         addLayer(new HumanoidArmorLayer<>(this,
             new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
             new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
             context.getModelManager()));
         addLayer(new WhiteTowerArmorLayer<>(this));
         addLayer(new LineageLayer<>(this));
      }
      @Override protected void setupRotations(Walker npc,PoseStack stack,float age,float bodyYaw,float delta,float scale) {
         stack.translate(0,.31*scale,0);
         stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180f-bodyYaw));
         stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90f));
      }
      @Override public ResourceLocation getTextureLocation(Walker npc){
         return WalkerPlayerView.walkerSkin(npc).texture();
      }
   }

   private static final class Renderer extends EntityRenderer<Walker> {
      private final Map<Walker, WalkerPlayerView> views = new WeakHashMap<>();
      private NativeGreetingRenderer greetingRenderer;
      private GroundRestRenderer groundRest,slimGroundRest;
      private RestraintRenderer restrained,slimRestrained;
      private NativeGreetingRenderer slimGreetingRenderer;
      private WalkerClient.DuelRenderer duelRenderer;
      private WalkerClient.DuelRenderer slimDuelRenderer;
      private WalkerClient.SkeletonWalkerRenderer skeletonRenderer;
      private final Context context;

      private Renderer(Context var1) {
         super(var1);
         this.context = var1;
         this.shadowRadius = 0.45F;
      }

      public void render(Walker var1, float var2, float var3, PoseStack var4, MultiBufferSource var5, int var6) {
         if (var1.isLawfullyRestrained()) {
            boolean slim = WalkerPlayerView.walkerSkin(var1).model() == Model.SLIM;
            if (slim && slimRestrained == null) slimRestrained = new RestraintRenderer(context, true);
            if (!slim && restrained == null) restrained = new RestraintRenderer(context, false);
            (slim ? slimRestrained : restrained).render(var1,var2,var3,var4,var5,var6);
            return;
         }
         if(var1.hasPose(net.minecraft.world.entity.Pose.SLEEPING)&&var1.getSleepingPos().isEmpty()){
            boolean slim=WalkerPlayerView.walkerSkin(var1).model()==Model.SLIM;
            if(slimGroundRest==null&&slim)slimGroundRest=new GroundRestRenderer(context,true);
            if(groundRest==null&&!slim)groundRest=new GroundRestRenderer(context,false);
            (slim?slimGroundRest:groundRest).render(var1,var2,var3,var4,var5,var6);
            return;
         }
         if (!UndeadSix.render(this.context, var1, var2, var3, var4, var5, var6)) {
            if (var1.undeadStage() == 2) {
               if (this.skeletonRenderer == null) {
                  this.skeletonRenderer = new WalkerClient.SkeletonWalkerRenderer(this.context);
               }

               this.skeletonRenderer.render(var1, var2, var3, var4, var5, var6);
            } else if (useNativeAttackPose(var1)) {
               if (WalkerPlayerView.walkerSkin(var1).model() == Model.SLIM) {
                  if (this.slimDuelRenderer == null) {
                     this.slimDuelRenderer = new WalkerClient.DuelRenderer(this.context, true);
                  }

                  this.slimDuelRenderer.render(var1, var2, var3, var4, var5, var6);
               } else {
                  if (this.duelRenderer == null) {
                     this.duelRenderer = new WalkerClient.DuelRenderer(this.context, false);
                  }

                  this.duelRenderer.render(var1, var2, var3, var4, var5, var6);
               }
            } else if (var1.level() instanceof ClientLevel var7) {
               WalkerPlayerView var14 = this.views.computeIfAbsent(var1, var1x -> new WalkerPlayerView(var7, var1x));
               var14.prepare(var1);

               try {
                  var14.prepareGreeting(var1, var3);
                  if (!var14.nativeGreetingDrawing()) {
                     EntityRenderer var15 = this.entityRenderDispatcher.getRenderer(var14);
                     var15.render(var14, var2, var3, var4, var5, var6);
                     if (var15 instanceof LivingEntityRenderer var16) {
                        var14.inspectGreeting(var1, var16.getModel());
                        var14.traceOncePerTick(var1, var16.getModel());
                     }

                     return;
                  }

                  boolean var9 = var14.getSkin().model() == Model.SLIM;
                  NativeGreetingRenderer var10;
                  if (var9) {
                     if (this.slimGreetingRenderer == null) {
                        this.slimGreetingRenderer = new NativeGreetingRenderer(this.context, true);
                     }

                     var10 = this.slimGreetingRenderer;
                  } else {
                     if (this.greetingRenderer == null) {
                        this.greetingRenderer = new NativeGreetingRenderer(this.context, false);
                     }

                     var10 = this.greetingRenderer;
                  }

                  var10.render(var14, var2, var3, var4, var5, var6);
                  var14.inspectGreeting(var1, var10.getModel());
               } finally {
                  var14.finish();
               }
            }
         }
      }

      public ResourceLocation getTextureLocation(Walker var1) {
         return WalkerPlayerView.STEVE;
      }
   }

   private static final class SkeletonWalkerRenderer extends MobRenderer<Walker, HumanoidModel<Walker>> {
      static final ResourceLocation BONE = ResourceLocation.withDefaultNamespace("textures/entity/skeleton/skeleton.png");

      SkeletonWalkerRenderer(Context var1) {
         super(var1, new HumanoidModel(var1.bakeLayer(ModelLayers.SKELETON)), 0.45F);
         this.addLayer(new ItemInHandLayer(this, var1.getItemInHandRenderer()));
         this.addLayer(
            new HumanoidArmorLayer(
               this,
               new HumanoidModel(var1.bakeLayer(ModelLayers.SKELETON_INNER_ARMOR)),
               new HumanoidModel(var1.bakeLayer(ModelLayers.SKELETON_OUTER_ARMOR)),
               var1.getModelManager()
            )
         );
      }

      public ResourceLocation getTextureLocation(Walker var1) {
         return BONE;
      }
   }
}

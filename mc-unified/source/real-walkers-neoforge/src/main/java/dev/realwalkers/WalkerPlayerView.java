package dev.realwalkers;

import com.mojang.authlib.GameProfile;
import dev.realwalkers.mixin.WalkerGaitAccess;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class WalkerPlayerView extends AbstractClientPlayer {
   static final ResourceLocation STEVE = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
   private static final PlayerSkin SKIN = new PlayerSkin(STEVE, null, null, null, Model.WIDE, true);
   private Walker source;
   CharacterLineage lineage(){return source==null?CharacterLineage.UNSET:source.lineage();}
   private ResourceLocation nativeEtfSkin;
   private float greetingPartialTick;
   private final GreetingClient greeting = new GreetingClient();
   private int lastFallbackGaitTick = Integer.MIN_VALUE;
   private int lastProbe = Integer.MIN_VALUE;

   WalkerPlayerView(ClientLevel var1, Walker var2) {
      super(var1, new GameProfile(var2.getUUID(), "RealWalker"));
      this.setId(var2.getId());
   }

   private int useSeenAt=Integer.MIN_VALUE;
   private net.minecraft.world.InteractionHand seenHand;

   void prepare(Walker var1) {
      this.source = var1;
      if(!var1.isUsingItem()){
         useSeenAt=Integer.MIN_VALUE;seenHand=null;
      }else if(useSeenAt==Integer.MIN_VALUE||seenHand!=var1.getUsedItemHand()){
         useSeenAt=var1.tickCount;seenHand=var1.getUsedItemHand();
      }
      this.nativeEtfSkin = NpcNativeBlink.prepare(this,var1);
      this.setPos(var1.getX(), var1.getY(), var1.getZ());
      this.xo = var1.xo;
      this.yo = var1.yo;
      this.zo = var1.zo;
      this.xOld = var1.xOld;
      this.yOld = var1.yOld;
      this.zOld = var1.zOld;
      this.setYRot(var1.getYRot());
      this.setXRot(var1.getXRot());
      this.yRotO = var1.yRotO;
      this.xRotO = var1.xRotO;
      this.yBodyRot = var1.yBodyRot;
      this.yBodyRotO = var1.yBodyRotO;
      this.yHeadRot = var1.yHeadRot;
      this.yHeadRotO = var1.yHeadRotO;
      var mount=var1.getVehicle();
      if(mount!=null&&net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mount.getType())
             .toString().equals("trotting_wagons:conestoga_wagon")){
         // The seat supplies the body heading; the head can glance without
         // swinging the torso or legs sideways through the wagon.
         float front=mount.getYRot(), previous=mount.yRotO;
         float glance=net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(var1.getYHeadRot()-front),-22,22);
         this.setYRot(front);this.yRotO=previous;
         this.yBodyRot=front;this.yBodyRotO=previous;
         this.yHeadRot=front+glance;this.yHeadRotO=previous+glance;
      }
      this.setPose(var1.getPose());
      this.setOnGround(var1.onGround());
      this.setShiftKeyDown(var1.isShiftKeyDown());
      this.setSprinting(var1.isSprinting());
      this.setSwimming(var1.isSwimming());
      this.tickCount = var1.tickCount;
      this.hurtTime = var1.hurtTime;
      this.deathTime = var1.deathTime;
      this.attackAnim = var1.attackAnim;
      this.oAttackAnim = var1.oAttackAnim;
      this.swinging = var1.swinging;
      this.swingTime = var1.swingTime;
      this.swingingArm = var1.swingingArm;
      double var2 = this.getX() - this.xo;
      double var4 = this.getY() - this.yo;
      double var6 = this.getZ() - this.zo;
      this.setDeltaMovement(var2, var4, var6);
      this.deltaMovementOnPreviousTick = this.getDeltaMovement();
      // A render retry may skip client ticks, or render this proxy more than once.
      // Use the source's limb phase, not an independent clock driven by visibility.
      if (this.walkAnimation instanceof WalkerGaitAccess gait
         && var1.walkAnimation instanceof WalkerGaitAccess sourceGait) {
         this.walkAnimation.setSpeed(var1.walkAnimation.speed());
         gait.godone$setPreviousSpeed(sourceGait.godone$getPreviousSpeed());
         gait.godone$setGaitPosition(var1.walkAnimation.position());
      } else if (this.lastFallbackGaitTick != this.tickCount) {
         // Preserve the legacy behavior if this optional client mixin is unavailable.
         this.walkAnimation.update(var1.walkAnimation.speed(), 1.0F);
         this.lastFallbackGaitTick = this.tickCount;
      }
   }

   void prepareGreeting(Walker var1, float var2) {
      this.greetingPartialTick = var2;
      this.greeting.update(this, var1);
   }

   void applyNativeGreeting(HumanoidModel<?> var1) {
      this.greeting.apply(var1, this.greetingPartialTick);
   }

   boolean nativeGreetingDrawing() {
      return this.source != null && this.greeting.nativeActive();
   }

   void inspectGreeting(Walker var1, EntityModel<?> var2) {
      this.greeting.inspect(var1, var2);
   }

   void traceOncePerTick(Walker var1, EntityModel<?> var2) {
      if (this.lastProbe != var1.tickCount) {
         this.lastProbe = var1.tickCount;
         TouchReadback.record(var1, var2);
      }
   }

   public static boolean backsTrackedWalker(Entity var0) {
      if (!(var0 instanceof WalkerPlayerView var1)) {
         return false;
      } else {
         Walker var2 = var1.source;
         return var2 != null
            && !var2.isRemoved()
            && var2.level() == var1.level()
            && var2.getId() == var1.getId()
            && var2.getUUID().equals(var1.getUUID())
            && var2.level().getEntity(var2.getId()) == var2;
      }
   }

   int angelWings() {
      return this.source == null ? 0 : this.source.angelWings();
   }

   void finish() {
      this.source = null;
   }

   protected PlayerInfo getPlayerInfo() {
      return null;
   }

   public PlayerSkin getSkin() {
      if(this.source==null)return SKIN;
      if(this.nativeEtfSkin!=null)
         return new PlayerSkin(this.nativeEtfSkin,null,null,null,this.source.assignedSkinKey().endsWith(":slim")?Model.SLIM:Model.WIDE,false);
      return walkerSkin(this.source);
   }

   static PlayerSkin walkerSkin(Walker npc) {
      if (npc.isZombieAppearance()) return ProceduralWounds.skin(npc.getUUID(), npc.undeadStage());
      String key = npc.assignedSkinKey();
      if (key.length() != 69 || !(key.endsWith(":slim") || key.endsWith(":wide"))
         || !dev.realwalkers.skins.NpcSkinCatalog.validDigest(key.substring(0, 64))) return SKIN;
      ResourceLocation sprite = ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/npc_pool/" + key.substring(0, 64) + ".png");
      if (net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(sprite).isEmpty()) return SKIN;
      return new PlayerSkin(NpcSkinMotion.sampled(npc, key.substring(0,64), sprite), null, null, null, key.endsWith(":slim") ? Model.SLIM : Model.WIDE, false);
   }

   boolean zombieAppearance() {
      return this.source != null && this.source.isZombieAppearance();
   }

   @Override
   public boolean isModelPartShown(PlayerModelPart part) {
      // A render proxy never receives the player's model-customisation packet.
      // Draw the six skin overlays; their original alpha still controls coverage.
      return this.zombieAppearance() || part != PlayerModelPart.CAPE || super.isModelPartShown(part);
   }

   public boolean isSpectator() {
      return false;
   }

   public boolean isCreative() {
      return false;
   }

   public Component getName() {
      return this.source == null ? super.getName() : this.source.getName();
   }

   public boolean isInvisible() {
      return this.source != null && this.source.isInvisible();
   }

   public Entity getVehicle() {
      return this.source == null ? null : this.source.getVehicle();
   }

   public boolean isPassenger() {
      return this.source != null && this.source.isPassenger();
   }

   public float getHealth() {
      return this.source == null ? super.getHealth() : this.source.getHealth();
   }

   public boolean isInWater() {
      return this.source != null && this.source.isInWater();
   }

   @Override
   public boolean isUsingItem() {
      return this.source!=null ? this.source.isUsingItem() : super.isUsingItem();
   }

   @Override
   public net.minecraft.world.InteractionHand getUsedItemHand() {
      return this.source!=null ? this.source.getUsedItemHand() : super.getUsedItemHand();
   }

   @Override
   public ItemStack getUseItem() {
      if(this.source==null)return super.getUseItem();
      var handStack=this.source.getItemInHand(this.source.getUsedItemHand());
      var dataStack=this.source.getUseItem();
      // On the client, the use flag and equipment can arrive in either order.
      // The held stack is authoritative; never animate an empty or cached item.
      return this.source.isUsingItem()&&!handStack.isEmpty()?handStack:dataStack;
   }

   @Override
   public int getUseItemRemainingTicks() {
      if(this.source==null)return super.getUseItemRemainingTicks();
      if(!this.source.isUsingItem()||getUseItem().isEmpty())return 0;
      int real=this.source.getUseItemRemainingTicks();
      if(real>0&&!this.source.getUseItem().isEmpty())return real;
      int full=getUseItem().getUseDuration(this.source);
      int elapsed=useSeenAt==Integer.MIN_VALUE?0:Math.max(0,this.source.tickCount-useSeenAt);
      return Math.max(0,full-elapsed);
   }

   @Override
   public int getTicksUsingItem() {
      if(this.source==null)return super.getTicksUsingItem();
      if(!this.source.isUsingItem()||getUseItem().isEmpty())return 0;
      return Math.max(0,getUseItem().getUseDuration(this.source)-getUseItemRemainingTicks());
   }

   public ItemStack getItemBySlot(EquipmentSlot var1) {
      return this.source == null ? ItemStack.EMPTY : this.source.getItemBySlot(var1);
   }

   public Vec3 getDeltaMovementLerped(float var1) {
      return this.getDeltaMovement();
   }
}

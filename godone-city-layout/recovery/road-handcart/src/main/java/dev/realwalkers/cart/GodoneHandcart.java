package dev.realwalkers.cart;

import java.util.UUID;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;

/** An ordinary Godone entity which uses Minecraft's authoritative collision step. It never sets a follow position directly. */
public final class GodoneHandcart extends Entity {
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(GodoneHandcart.class,EntityDataSerializers.BYTE);
    private final SimpleContainer cargo=new SimpleContainer(27){
        @Override public boolean stillValid(Player p){return GodoneHandcart.this.isAlive()&&p.distanceToSqr(GodoneHandcart.this)<36;}
    };
    private UUID operator;
    private static final ResourceLocation LOAD=ResourceLocation.parse("aeroprobe:handcart_handle_load");
    private static final AttributeModifier LOAD_MODIFIER=new AttributeModifier(LOAD,-.46,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final boolean DIAGNOSTIC=!System.getProperty("godone.handcartProof","").isEmpty();
    private double speed;
    private boolean dragged;
    public GodoneHandcart(EntityType<? extends GodoneHandcart> type,Level world){super(type,world);blocksBuilding=true;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){builder.define(MODE,(byte)0);}
    @Override public boolean isPickable(){return isAlive();}
    @Override public boolean canBeCollidedWith(){return isAlive();}
    @Override public boolean isPushable(){return false;}
    @Override public boolean canCollideWith(Entity e){return e.isAlive() && (operator==null||!operator.equals(e.getUUID())) && (e.canBeCollidedWith()||e.isPushable());}
    public byte modeId(){return entityData.get(MODE);}
    public UUID currentOperator(){return operator;}
    public boolean wasCollisionLimited(){return dragged;}
    public int cargoAmount(){int sum=0;for(int i=0;i<cargo.getContainerSize();i++)sum+=cargo.getItem(i).getCount();return sum;}
    SimpleContainer proofCargo(){return cargo;}
    /** Initializes an empty, newly dispatched trade cart; never overwrites existing cargo. */
    public boolean loadTradeCargo(ItemStack goods){
        if(level().isClientSide||goods.isEmpty()||cargoAmount()!=0||operator!=null)return false;
        cargo.setItem(0,goods.copy());return true;
    }
    @Override public boolean shouldBeSaved(){return !getTags().contains("godone-traffic-qa")&&super.shouldBeSaved();}
    @Override public boolean save(CompoundTag tag){return !getTags().contains("godone-traffic-qa")&&super.save(tag);}
    private static byte modeId(HandcartGeometry.Mode m){return m==HandcartGeometry.Mode.PULL?(byte)1:(byte)2;}
    public boolean grabHandle(LivingEntity user,HandcartGeometry.Mode mode){
        if(level().isClientSide||!isAlive()||!user.isAlive()||level()!=user.level()||user.isPassenger()
          ||user.distanceToSqr(this)>5.8 || (operator!=null&&!operator.equals(user.getUUID())))return false;
        var side=HandcartGeometry.handleSide(getX(),getZ(),user.getX(),user.getZ(),getYRot());
        if(side*mode.stance<.34||!user.hasLineOfSight(this))return false;
        var attr=user.getAttribute(Attributes.MOVEMENT_SPEED);
        if(operator==null&&attr!=null&&attr.hasModifier(LOAD))return false;
        if(attr!=null&&!attr.hasModifier(LOAD))attr.addTransientModifier(LOAD_MODIFIER);
        operator=user.getUUID();entityData.set(MODE,modeId(mode));speed=0;return true;
    }
    public void releaseHandle(LivingEntity who){
        if(operator!=null&&who!=null&&operator.equals(who.getUUID()))releaseHandle();
    }
    private void releaseHandle(){
        if(operator!=null&&level() instanceof ServerLevel sl&&sl.getEntity(operator) instanceof LivingEntity old){
            var attr=old.getAttribute(Attributes.MOVEMENT_SPEED);
            if(attr!=null)attr.removeModifier(LOAD);
        }
        operator=null;entityData.set(MODE,(byte)0);speed=0;
    }
    @Override public void remove(RemovalReason reason){
        releaseHandle();super.remove(reason);
    }
    @Override public InteractionResult interact(Player p,InteractionHand hand){
        if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
        if(p.isShiftKeyDown()){
            if(!level().isClientSide){
                if(p.getUUID().equals(operator)){releaseHandle(p);return InteractionResult.CONSUME;}
                var side=HandcartGeometry.handleSide(getX(),getZ(),p.getX(),p.getZ(),getYRot());
                var mode=side>=0?HandcartGeometry.Mode.PULL:HandcartGeometry.Mode.PUSH;
                if(!grabHandle(p,mode))p.displayClientMessage(Component.literal("请站到前把手拉车，或站到后把手推车。"),true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if(!level().isClientSide)p.openMenu(new SimpleMenuProvider((n,inventory,user)->ChestMenu.threeRows(n,inventory,cargo),Component.literal("小货车 · 27 格")));
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public void tick(){
        super.tick();
        if(!(level() instanceof ServerLevel level))return;
        var old=getDeltaMovement(); double dy=isNoGravity()?0:Math.max(-.31,old.y()-.045);
        double dx=0,dz=0;
        if(operator!=null){
            var e=level.getEntity(operator);
            if(!(e instanceof LivingEntity person)||!person.isAlive()||person.isPassenger()||person.distanceToSqr(this)>HandcartGeometry.HOLD_RADIUS*HandcartGeometry.HOLD_RADIUS){
                if(DIAGNOSTIC)LogUtils.getLogger().info("GODONE_HANDCART_HANDLE_RELEASE reason={} separation={}",
                    e==null?"actor_unloaded":!e.isAlive()?"actor_dead":e.isPassenger()?"actor_mounted":"too_far",
                    e==null?Double.NaN:Math.sqrt(e.distanceToSqr(this)));
                releaseHandle();
            }else{
                var mode=modeId()==1?HandcartGeometry.Mode.PULL:HandcartGeometry.Mode.PUSH;
                // Follow the desired hand stance in front/behind the walker, not a fixed cart teleport.
                var goal=HandcartGeometry.target(mode,person.getX(),person.getZ(),person.getYRot());
                var sx=goal.wantX()-getX();var sz=goal.wantZ()-getZ();double len=Math.hypot(sx,sz);
                speed=HandcartGeometry.modeSpeed(speed,false,len>.035);
                if(len>.035){var step=Math.min(speed,len);dx=sx/len*step;dz=sz/len*step;}
                float gap=Mth.wrapDegrees((float)goal.desiredYaw()-getYRot());
                setYRot(getYRot()+Mth.clamp(gap,-9,9));
            }
        }
        var before=position();setDeltaMovement(dx,dy,dz);move(MoverType.SELF,new Vec3(dx,dy,dz));
        var actual=position().subtract(before);
        dragged=(Math.abs(dx)+Math.abs(dz))>.012&&Math.hypot(actual.x,actual.z)<.006;
        if(dragged)speed=0;
        if(DIAGNOSTIC&&tickCount%10==0){
            var e=operator==null?null:level.getEntity(operator);
            LogUtils.getLogger().info("GODONE_HANDCART_STEP mode={} operator_position={} operator_yaw={} separation={} wanted=[{},{}] actual=[{},{}] collided={}",
                modeId(),e==null?null:e.position(),e==null?null:e.getYRot(),e==null?Double.NaN:Math.sqrt(e.distanceToSqr(this)),dx,dz,actual.x,actual.z,dragged);
        }
        setDeltaMovement(0,onGround()?0:dy*.96,0);
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag){
        var data=NonNullList.withSize(27,ItemStack.EMPTY);
        for(int i=0;i<27;i++)data.set(i,cargo.getItem(i));
        ContainerHelper.saveAllItems(tag,data,registryAccess());
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag){
        var data=NonNullList.withSize(27,ItemStack.EMPTY);ContainerHelper.loadAllItems(tag,data,registryAccess());
        for(int i=0;i<27;i++)cargo.setItem(i,data.get(i));releaseHandle();
    }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount){
        if(level().isClientSide)return true;
        if(source.getEntity() instanceof Player p && p.getAbilities().mayBuild && (isInvulnerableTo(source)==false)){
            Containers.dropContents(level(),this,cargo);spawnAtLocation(Blocks.SPRUCE_PLANKS,4);discard();return true;
        }
        return false;
    }
}

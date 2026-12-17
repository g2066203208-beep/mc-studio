package dev.realwalkers.transport;

import dev.realwalkers.Walker;
import dev.realwalkers.Walkers;
import dev.realwalkers.WagonRoadApproach;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Persisted real cargo entity. A cart never carries, teleports, or replaces its walker. */
public final class Handcart extends Entity {
    public static final String NPC_CART="GodoneHandcart";
    private static final double FOLLOW=1.68, ENVELOPE=2.75;
    private final HandcartTrail trail=new HandcartTrail();
    private UUID puller;
    private int blockedTicks;
    private double travelSpeed;
    private long lastPaceLog;
    private final SimpleContainer cargo=new SimpleContainer(27) {
        @Override public boolean stillValid(Player p) {
            return !Handcart.this.isRemoved() && p.level()==level() && p.distanceToSqr(Handcart.this)<36;
        }
    };

    public Handcart(EntityType<? extends Handcart> type,Level level) {super(type,level);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {}
    @Override public boolean isPickable(){return !isRemoved();}
    @Override public boolean canBeCollidedWith(){return true;}
    @Override public boolean isPushable(){return false;}

    public static boolean ownsCart(Walker npc){return npc.getPersistentData().hasUUID(NPC_CART);}

    /** Route drivers pause rather than leaving an unloaded or blocked cargo entity behind. */
    public static boolean towReady(ServerLevel level,Walker npc) {
        return ownsCart(npc) && level.getEntity(npc.getPersistentData().getUUID(NPC_CART)) instanceof Handcart c
                && c.attachedTo(npc) && c.distanceToSqr(npc)<=ENVELOPE*ENVELOPE;
    }

    /** Explicit resource- and terrain-checked spawn. Cart and walker bind each other's UUID. */
    public static Handcart hitchNew(ServerLevel level,Walker npc,float departureYaw) {
        if(npc.level()!=level || !npc.isAlive() || npc.isPassenger() || ownsCart(npc))return null;
        var c=Walkers.HANDCART.get().create(level);
        if(c==null)return null;
        Vec3 offset=Vec3.directionFromRotation(0,departureYaw).scale(-FOLLOW);
        Vec3 p=npc.position().add(offset);
        c.moveTo(p.x,p.y,p.z,departureYaw,0);
        c.setCustomName(Component.literal("Cargo Handcart"));
        if(!safeSurface(level,c,p) || !level.addFreshEntity(c))return null;
        c.puller=npc.getUUID();
        npc.getPersistentData().putUUID(NPC_CART,c.getUUID());
        c.seed(npc);
        return c;
    }

    /** Bounded read-only copy; sending a stack elsewhere does not modify this cart. */
    public java.util.List<ItemStack> cargoSnapshot(){
        var result=new java.util.ArrayList<ItemStack>(cargo.getContainerSize());
        for(int i=0;i<cargo.getContainerSize();i++)result.add(cargo.getItem(i).copy());
        return java.util.List.copyOf(result);
    }
    public boolean anyCargo(java.util.function.Predicate<net.minecraft.world.item.ItemStack> matches){
        for(int i=0;i<cargo.getContainerSize();i++)if(matches.test(cargo.getItem(i).copy()))return true;
        return false;
    }

    public void loadTradeGoods(net.minecraft.world.item.ItemStack stack){if(level() instanceof ServerLevel && !stack.isEmpty()) cargo.addItem(stack.copy());}

    public boolean detach(ServerLevel level) {
        if(puller==null)return false;
        // Do not unbind an unloaded puller, to keep the persisted link consistent.
        if(!(level.getEntity(puller) instanceof Walker npc))return false;
        var tag=npc.getPersistentData();
        if(tag.hasUUID(NPC_CART) && getUUID().equals(tag.getUUID(NPC_CART)))tag.remove(NPC_CART);
        puller=null;trail.clear();blockedTicks=0;travelSpeed=0;
        return true;
    }

    public boolean attachedTo(Walker npc){return npc.getUUID().equals(puller)
        && ownsCart(npc) && npc.getPersistentData().getUUID(NPC_CART).equals(getUUID());}

    @Override public void tick() {
        super.tick();
        if(!(this.level() instanceof ServerLevel world) || puller==null) return;
        if(!(world.getEntity(puller) instanceof Walker npc) || !npc.isAlive() || !attachedTo(npc)
                || npc.isPassenger()) {trail.clear();travelSpeed=0;return;}
        if(this.distanceToSqr(npc)>ENVELOPE*ENVELOPE) {
            npc.getNavigation().stop();
            trail.clear();travelSpeed=0;
            return;  // An interrupted tow is stopped on both sides; never catch up by teleporting.
        }
        if(trail.behind(FOLLOW)==null)seed(npc);
        trail.push(at(npc));
        var target=trail.behind(FOLLOW);
        if(target==null)return;
        Vec3 goal=new Vec3(target.x(),target.y(),target.z());
        Vec3 delta=goal.subtract(position());
        double horizontal=delta.horizontalDistance();
        if(horizontal<.025){travelSpeed=0;return;}
        float heading=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        double gate=WagonRoadApproach.gateDistance(this,delta.x,delta.z);
        double targetSpeed=WagonMotionPolicy.handTarget(Mth.wrapDegrees(heading-getYRot()),gate,horizontal);
        travelSpeed=WagonMotionPolicy.step(travelSpeed,targetSpeed,WagonMotionPolicy.HAND_ACCEL,WagonMotionPolicy.HAND_BRAKE);
        // Never slide past the physical trail hitch point even if the puller just stopped abruptly.
        double scale=Math.min(1,travelSpeed/horizontal);
        double advanceY=delta.y*scale;
        if(Math.abs(advanceY)>.60 || Math.abs(delta.y)>1.2) {
            stop(npc);
            return;
        }
        Vec3 wanted=new Vec3(delta.x*scale,advanceY,delta.z*scale);
        Vec3 next=position().add(wanted);
        if(!safeSurface(world,this,next)){stop(npc);return;}
        Vec3 was=position();
        this.move(MoverType.SELF,wanted);
        Vec3 out=position().subtract(was);
        if(out.horizontalDistanceSqr()<.0001){stop(npc);return;}
        blockedTicks=0;
        travelSpeed=out.horizontalDistance();
        if(Boolean.getBoolean("godone.qa.wagonMotion")&&world.getGameTime()>=lastPaceLog+5){
            lastPaceLog=world.getGameTime();
            com.mojang.logging.LogUtils.getLogger().info("GODONE_HANDCART_NATIVE_PACE cart={} movedBlocksPerTick={} goalBlocksPerTick={} gateAhead={}",
                getUUID(),travelSpeed,targetSpeed,gate);
        }
        setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-out.x,out.z)),22));
    }

    private void stop(Walker npc){
        travelSpeed=0; // Real wall/collision is an immediate interlock, not a scripted slow motion.
        if(++blockedTicks>=2) npc.getNavigation().stop();
    }
    private void seed(Walker npc) {
        trail.clear();
        trail.push(at(this));
        trail.push(at(npc));
    }
    private static HandcartTrail.Sample at(Entity e){return new HandcartTrail.Sample(e.getX(),e.getY(),e.getZ());}

    private static boolean safeSurface(ServerLevel world,Handcart c,Vec3 next){
        var bb=c.getBoundingBox().move(next.subtract(c.position()));
        if(!world.getWorldBorder().isWithinBounds(bb))return false;
        for(double dx:new double[]{-.31,.31})for(double dz:new double[]{-.31,.31}) {
            var p=BlockPos.containing(next.x+dx,next.y+.02,next.z+dz);
            var loaded=world.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);
            if(loaded==null || !loaded.getFluidState(p).isEmpty())return false;
            boolean support=false;
            for(int k=0;k<=1;k++) {
                var g=p.below(k);
                var state=loaded.getBlockState(g);
                var shape=state.getCollisionShape(world,g);
                if(!shape.isEmpty()) {
                    double top=g.getY()+shape.max(Direction.Axis.Y);
                    if(top>=next.y-.53 && top<=next.y+.03){support=true;break;}
                }
            }
            if(!support)return false;
        }
        return world.noCollision(c,bb);
    }

    @Override public InteractionResult interact(Player player, InteractionHand hand){
        if (player.isSpectator())return InteractionResult.PASS;
        if (!level().isClientSide) player.openMenu(new SimpleMenuProvider(
            (id,inventory,p)->ChestMenu.threeRows(id,inventory,cargo),getDisplayName()));
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag){
        puller=tag.hasUUID("Puller")?tag.getUUID("Puller"):null;
        cargo.clearContent();
        ContainerHelper.loadAllItems(tag.getCompound("Cargo"),cargo.getItems(),registryAccess());
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag){
        if(puller!=null)tag.putUUID("Puller",puller);
        var data=new CompoundTag();
        ContainerHelper.saveAllItems(data,cargo.getItems(),registryAccess());
        tag.put("Cargo",data);
    }
}

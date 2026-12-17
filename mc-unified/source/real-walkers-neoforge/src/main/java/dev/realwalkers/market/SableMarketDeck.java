package dev.realwalkers.market;

import com.jusipat.astikorcartsredux.entity.AbstractDrawnEntity;
import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.*;

final class SableMarketDeck {
    static final String LINK = "GodoneMobileMarketLink";
    static final ResourceLocation HAND_CART = ResourceLocation.parse("astikorcartsredux:hand_cart");
    private static final Map<ServerSubLevel, Vector3d> LAST_TARGET = new WeakHashMap<>();
    private static final Map<ServerSubLevel, Long> LAST_WARNING = new WeakHashMap<>();
    private SableMarketDeck() {}

    static int attach(ServerPlayer owner, Entity candidate, BlockPos first, BlockPos last) {
        if (!(candidate instanceof AbstractDrawnEntity cart) || !isHandcart(cart)
                || cart.level() != owner.level() || cart.distanceToSqr(owner) > 36.0
                || cart.getPulling() != owner) {
            return tell(owner, "请先亲手拉着一辆附近的 Astikor 手拉车。", false);
        }
        ServerLevel level=owner.serverLevel();
        var container=SubLevelContainer.getContainer(level);
        if (container==null) return tell(owner,"当前世界没有启用可移动方块平台。",false);
        if (linkFor(container, cart.getUUID()) != null)
            return tell(owner,"这辆手拉车已经挂了一套摊面。",false);

        int dx=Math.abs(first.getX()-last.getX())+1,dz=Math.abs(first.getZ()-last.getZ())+1;
        int dy=Math.abs(first.getY()-last.getY())+1;
        if (dx>3||dz>3||(dx>2&&dz>2)||dy>3)
            return tell(owner,"请选不超过两格宽、三格长、三层高的车上摆设。",false);
        var parts=new LinkedHashSet<BlockPos>();
        for (var mutable:BlockPos.betweenClosed(first,last)) {
            BlockPos pos=mutable.immutable();
            if (!level.hasChunkAt(pos)||!level.getWorldBorder().isWithinBounds(pos)
                    ||owner.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)>64.0
                    ||cart.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)>25.0
                    ||!level.mayInteract(owner,pos)||Sable.HELPER.getContaining(level,pos)!=null)
                return tell(owner,"整套摊面须在这辆车旁的已加载地块内。",false);
            BlockState state=level.getBlockState(pos);
            if (state.isAir()) continue;
            if (unsafe(level,pos,state))
                return tell(owner,"这套摆设含不能搬上车的流体、活动机械或技术方块。",false);
            parts.add(pos);
        }
        if (parts.isEmpty()||!connected(parts))
            return tell(owner,"至少选一个方块，所有摊面方块必须相连。",false);
        for(var pos:parts)if(!capturesPartner(level,pos,parts))
            return tell(owner,"双格门、床等必须把两半同时选进车上。",false);

        var bounds=BoundingBox3i.from(parts);
        var box=new AABB(bounds.minX(),bounds.minY(),bounds.minZ(),1+bounds.maxX(),1+bounds.maxY(),1+bounds.maxZ());
        if (!level.getEntities(owner,box,entity->entity!=cart&&entity.isAlive()).isEmpty())
            return tell(owner,"请先让摊面选区内的实体离开。",false);
        if (owner.getBoundingBox().intersects(box)) return tell(owner,"不要站在要搬的摊面里。",false);
        BlockPos anchor=parts.stream().min(Comparator.comparingDouble(pos->cart.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5))).orElseThrow();
        // Native Sable movement owns source removal and writes actual block entities into the new plot.
        // Never restore or drop a second copy if the assembly engine reports an error.
        try {
            var sub=SubLevelAssemblyHelper.assembleBlocks(level,anchor,parts,bounds);
            var spot=deckAnchor(sub);
            var offset=spot.sub(cart.getX(),cart.getY(),cart.getZ())
                    .rotateY(Math.toRadians(cart.getYRot()));
            var tag=sub.getUserDataTag() == null?new CompoundTag():sub.getUserDataTag().copy();
            var link=new CompoundTag();link.putUUID("Cart",cart.getUUID());link.putUUID("Owner",owner.getUUID());
            link.putDouble("X",offset.x);link.putDouble("Y",offset.y);link.putDouble("Z",offset.z);
            link.putFloat("Yaw",cart.getYRot());link.putInt("Blocks",parts.size());tag.put(LINK,link);
            sub.setUserDataTag(tag);
            sub.setName("Godone · 手拉移动摊面");
            return tell(owner,"已将 "+parts.size()+" 个真实方块挂上摊车。",true);
        } catch (RuntimeException ex) {
            LogUtils.getLogger().error("Mobile stall native assembly failed; no duplicate rollback was attempted",ex);
            return tell(owner,"移动平台未能组装。系统没有复制或补发任何方块。",false);
        }
    }

    private static boolean unsafe(ServerLevel level,BlockPos p,BlockState state) {
        Block b=state.getBlock();
        return !state.getFluidState().isEmpty() || state.getDestroySpeed(level,p)<0
                || b instanceof MovingPistonBlock || b instanceof PistonHeadBlock || b instanceof NetherPortalBlock
                || b instanceof EndPortalBlock || b instanceof EndGatewayBlock || b instanceof StructureBlock
                || b instanceof JigsawBlock || b instanceof CommandBlock || b instanceof FallingBlock
                || state.hasProperty(BlockStateProperties.EXTENDED)&&state.getValue(BlockStateProperties.EXTENDED);
    }

    private static boolean capturesPartner(ServerLevel l,BlockPos p,Set<BlockPos> parts) {
        var s=l.getBlockState(p);
        if(s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)){
            var other=s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER?p.below():p.above();
            if(!parts.contains(other)||l.getBlockState(other).getBlock()!=s.getBlock()) return false;
        }
        if(s.getBlock() instanceof BedBlock){
            var face=s.getValue(BedBlock.FACING);
            var other=p.relative(s.getValue(BedBlock.PART)==BedPart.FOOT?face:face.getOpposite());
            if(!parts.contains(other)||l.getBlockState(other).getBlock()!=s.getBlock()) return false;
        }
        if(s.getBlock() instanceof ChestBlock&&s.getValue(ChestBlock.TYPE)!=net.minecraft.world.level.block.state.properties.ChestType.SINGLE){
            var other=p.relative(ChestBlock.getConnectedDirection(s));
            if(!parts.contains(other)||l.getBlockState(other).getBlock()!=s.getBlock()) return false;
        }
        return true;
    }

    static boolean connected(Set<BlockPos> blocks) {
        if (blocks.isEmpty()) return false;
        Set<BlockPos> seen=new HashSet<>();
        Deque<BlockPos> queue=new ArrayDeque<>();
        queue.add(blocks.iterator().next());
        while(!queue.isEmpty()){
            var here=queue.removeFirst();
            if(!seen.add(here))continue;
            for(Direction direction:Direction.values()){
                var around=here.relative(direction);
                if(blocks.contains(around)&&!seen.contains(around))queue.addLast(around);
            }
        }
        return seen.size()==blocks.size();
    }

    static int detach(ServerPlayer p,Entity e) {
        if (!(e instanceof AbstractDrawnEntity cart)||!isHandcart(cart)||e.distanceToSqr(p)>36
                ||p.level()!=e.level())return tell(p,"请靠近自己的手拉摊车。",false);
        var c=SubLevelContainer.getContainer(p.serverLevel());
        var sub=c==null?null:linkFor(c,cart.getUUID());
        if(sub==null)return tell(p,"这辆车没有已加载的摊面。",false);
        var metadata=sub.getUserDataTag().copy();
        if(!p.getUUID().equals(metadata.getCompound(LINK).getUUID("Owner")))
            return tell(p,"只有挂上摊面的人才能卸开。",false);
        metadata.remove(LINK);sub.setUserDataTag(metadata);LAST_TARGET.remove(sub);
        if(cart.getPulling()==p)cart.setPulling(null);
        return tell(p,"已松开。实际方块和库存仍留在原位置的移动平台。",true);
    }

    static int status(ServerPlayer p,Entity e){
        var container=SubLevelContainer.getContainer(p.serverLevel());
        if(container==null||e.level()!=p.level()||e.distanceToSqr(p)>36)
            return tell(p,"附近没有已加载的摊车。",false);
        var sub=linkFor(container,e.getUUID());
        if(sub==null)return tell(p,"没有连接的摊面。",false);
        var link=sub.getUserDataTag().getCompound(LINK);
        return tell(p,"已连接原生移动摊面，装配时有 "+link.getInt("Blocks")+" 个方块。",true);
    }

    private static ServerSubLevel linkFor(ServerSubLevelContainer c,UUID cart){
        for(var sub:c.getAllSubLevels()){
            var root=sub.getUserDataTag();
            if(root==null||sub.isRemoved())continue;
            var n=root.getCompound(LINK);
            if(n.hasUUID("Cart")&&n.getUUID("Cart").equals(cart))return sub;
        }
        return null;
    }

    static void tick(MinecraftServer server){
        for(var level:server.getAllLevels()){
            var c=SubLevelContainer.getContainer(level);
            if(c==null||c.physicsSystem().getPaused())continue;
            for(var sub:c.getAllSubLevels()){
                var root=sub.getUserDataTag();
                if(root==null||sub.isRemoved())continue;
                var n=root.getCompound(LINK);
                if(!n.hasUUID("Cart")||!n.hasUUID("Owner"))continue;
                if(!(level.getEntity(n.getUUID("Cart")) instanceof AbstractDrawnEntity cart)||!isHandcart(cart)){
                    LAST_TARGET.remove(sub);continue;
                }
                follow(level,c,sub,cart,n);
            }
        }
    }

    private static Vector3d deckAnchor(ServerSubLevel sub){
        var p=sub.getPlot().getCenterBlock();
        return sub.logicalPose().transformPosition(new Vector3d(p.getX()+.5,p.getY()+.5,p.getZ()+.5));
    }

    private static void follow(ServerLevel level,ServerSubLevelContainer container,ServerSubLevel sub,AbstractDrawnEntity cart,CompoundTag n) {
        var system=container.physicsSystem();
        var body=system.getPhysicsHandle(sub);
        if(body==null||!body.isValid())return;
        var offset=new Vector3d(n.getDouble("X"),n.getDouble("Y"),n.getDouble("Z"));
        if(!offset.isFinite()||offset.lengthSquared()>26)return;
        var desired=offset.rotateY(-Math.toRadians(cart.getYRot())).add(cart.getX(),cart.getY(),cart.getZ());
        var anchor=deckAnchor(sub);
        var err=new Vector3d(desired).sub(anchor);
        if(err.lengthSquared()>9.0){
            // A separated cart cannot pull the deck through walls or across unloaded chunks.
            stall(sub,cart,"摊面离车太远，已停止牵引。");return;
        }
        if(err.lengthSquared()>.016&&!clearSweep(level,sub,err)){
            stall(sub,cart,"摊面前方被挡住，已停止牵引。");return;
        }
        var old=LAST_TARGET.put(sub,new Vector3d(desired));
        var feed=old==null?new Vector3d():new Vector3d(desired).sub(old).mul(20);
        cap(feed,6.0);
        var current=body.getLinearVelocity(new Vector3d());
        var velocity=feed.add(err.mul(11)).add(0,.48,0);
        cap(velocity,7.0);
        var linear=velocity.sub(current);cap(linear,1.30);
        var reference=new Quaterniond().rotateY(Math.toRadians(n.getFloat("Yaw")-cart.getYRot()));
        var delta=reference.mul(new Quaterniond(sub.logicalPose().orientation()).conjugate()).normalize();
        if(delta.w<0)delta.set(-delta.x,-delta.y,-delta.z,-delta.w);
        var angular=new Vector3d(delta.x,delta.y,delta.z).mul(14).sub(body.getAngularVelocity(new Vector3d()));
        cap(angular,1.8);
        if(linear.lengthSquared()>1e-6||angular.lengthSquared()>1e-6)
            body.addLinearAndAngularVelocity(linear,angular);
    }

    private static void cap(Vector3d v,double max) {
        double len=v.length();
        if(len>max)v.mul(max/len);
    }

    private static boolean clearSweep(ServerLevel level,ServerSubLevel sub,Vector3d difference){
        // This is a conservative block sweep for the next part of movement; the actual Sable body
        // and its full collision geometry remain authoritative and are never teleported.
        var b = new BoundingBox3d(sub.boundingBox());
        var d=new Vector3d(difference);cap(d,.6);
        // Trim the attached platform's standing base so existing floor contact doesn't jam it.
        AABB volume=new AABB(Math.min(b.minX(),b.minX()+d.x)+.035,Math.min(b.minY(),b.minY()+d.y)+.13,
                Math.min(b.minZ(),b.minZ()+d.z)+.035, Math.max(b.maxX(),b.maxX()+d.x)-.035,
                Math.max(b.maxY(),b.maxY()+d.y)-.035,Math.max(b.maxZ(),b.maxZ()+d.z)-.035);
        if(volume.getSize()>10.0)return false;
        for(var p:BlockPos.betweenClosed(BlockPos.containing(volume.minX,volume.minY,volume.minZ),
                BlockPos.containing(volume.maxX,volume.maxY,volume.maxZ))){
            if(!level.hasChunkAt(p))return false;
            for(var shape:level.getBlockState(p).getCollisionShape(level,p).toAabbs())
                if(shape.move(p).intersects(volume))return false;
        }
        return true;
    }

    private static void stall(ServerSubLevel sub,AbstractDrawnEntity cart,String message){
        LAST_TARGET.remove(sub);
        if(cart.getPulling() instanceof ServerPlayer p){
            cart.setPulling(null);
            long now=p.level().getGameTime();
            if(now-LAST_WARNING.getOrDefault(sub,Long.MIN_VALUE/2)>40){
                LAST_WARNING.put(sub,now);p.displayClientMessage(Component.literal(message),true);
            }
        }
    }

    private static boolean isHandcart(Entity e) {
        return HAND_CART.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
    }

    private static int tell(ServerPlayer p,String text,boolean ok){
        p.sendSystemMessage(Component.literal(text));return ok?1:0;
    }
}

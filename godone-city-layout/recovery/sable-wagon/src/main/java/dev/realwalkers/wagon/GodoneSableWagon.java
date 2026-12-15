package dev.realwalkers.wagon;

import com.mojang.brigadier.Command;
import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.constraint.RotaryConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.RotaryConstraintHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.*;
import java.util.function.ToDoubleFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

/** Explicit developer vehicle probe, only vanilla construction + Create cog blocks + Sable solver; no Aeronautics imports. */
@EventBusSubscriber(modid="aeroprobe")
public final class GodoneSableWagon {
    private static final String TAG="godone_freight_cart";
    private static final String VERSION="godone-block-freight-v1";
    private static final boolean ENABLED=Boolean.getBoolean("godone.sableWagonPrototype");
    private static final Map<MinecraftServer,Trial> trials=new IdentityHashMap<>();
    private record Wheel(UUID id,Vec3 jointFramePlot,Vec3 jointWheelPlot,RotaryConstraintHandle hinge,BlockPos treadPlot,WagonTreadBlock.GroundContact contact) {}
    private static final boolean TILED=Boolean.getBoolean("godone.sableWagonTiledTreadTrial");
    private static final boolean TORQUE_ROLL=Boolean.getBoolean("godone.sableWagonTorqueTrial");
    private static final class TractionAudit {
        final Vec3[] landStart=new Vec3[1]; final Vec3[] forward=new Vec3[1];
        final double[] drivenRotation=new double[4],peakAngularSpeed=new double[4],previousAngle=new double[4],airRotation=new double[4];
        final boolean[] known=new boolean[4];
        double maxSide,minimumUp=1,maximumJoint;
    }
    private static final IdentityHashMap<MinecraftServer,TractionAudit> traction=new IdentityHashMap<>();
    private static final IdentityHashMap<MinecraftServer,List<BlockPos>> observedTreads=new IdentityHashMap<>();
    private static final boolean TREAD=Boolean.getBoolean("godone.sableWagonTreadTrial");
    private static final String EXPERIMENT="godone-wheel-tread-temporary";
    private static final IdentityHashMap<MinecraftServer, dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer> temporaryContainers=new IdentityHashMap<>();
    private static final IdentityHashMap<MinecraftServer, List<ServerSubLevel>> temporaryParts=new IdentityHashMap<>();
    private static final IdentityHashMap<MinecraftServer, RollMetrics> rollMetrics=new IdentityHashMap<>();
    private record RollMetrics(double[] air,double[] ground,double[] rate,double[] last,Vec3[] start, boolean[] hasLast) {}
    private static void clearTrial(MinecraftServer server) {
        var c=temporaryContainers.remove(server);var parts=temporaryParts.remove(server);
        rollMetrics.remove(server);traction.remove(server);
        var watches=observedTreads.remove(server);
        if(watches!=null)watches.forEach(WagonTreadBlock::stopWatching);
        if(c==null||parts==null)return;
        int removed=0;
        for(int i=parts.size()-1;i>=0;i--){
            var item=parts.get(i);var tag=item.getUserDataTag();
            if(item.isRemoved()||tag==null||!tag.getBoolean(EXPERIMENT))continue;
            c.removeSubLevel(item,dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);removed++;
        }
        LogUtils.getLogger().info("GODONE_SABLE_CART_TEMP_CLEANUP {} remove_only_marked=true",removed);
    }
    static void cleanupForProof(MinecraftServer server){if(TREAD)clearTrial(server);}
    private record Trial(UUID owner,ServerLevel level,UUID frame,List<Wheel> wheels,int startTick,
                         double startY,double groundY,double baseSpread,double initialTyreBottom) {}
    private static Component c(String s){return Component.literal(s);}
    private static BlockPos at(BlockPos o,WagonBodyLayout.Cell a){return o.offset(a.x(),a.y(),a.z());}
    private static Vec3 v(org.joml.Vector3dc a){return new Vec3(a.x(),a.y(),a.z());}
    private static Vector3d j(Vec3 a){return new Vector3d(a.x,a.y,a.z);}
    @SubscribeEvent public static void register(RegisterCommandsEvent e) {
        if(!ENABLED)return;
        e.getDispatcher().register(Commands.literal("godone_sable_cart").requires(source->source.hasPermission(2))
            .then(Commands.literal("build").then(Commands.argument("ground",BlockPosArgument.blockPos()).executes(ctx->
                run(ctx.getSource(),BlockPosArgument.getLoadedBlockPos(ctx,"ground"),true))))
            .then(Commands.literal("body").then(Commands.argument("ground",BlockPosArgument.blockPos()).executes(ctx->
                run(ctx.getSource(),BlockPosArgument.getLoadedBlockPos(ctx,"ground"),false))))
            .then(Commands.literal("inspect").executes(ctx->inspect(ctx.getSource()))));
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){trials.remove(e.getServer());clearTrial(e.getServer());}
    private static boolean permitted(CommandSourceStack s) {
        return !s.getServer().isDedicatedServer() && s.getServer().getPlayerCount()==1
            && s.getEntity() instanceof ServerPlayer p 
            && (p.isCreative() || (TREAD&&TORQUE_ROLL&&GodoneSableWagonProof.allowedSpectator(p)))
            && p.serverLevel()==s.getServer().overworld()
            && s.getLevel().getChunkSource().getGenerator() instanceof FlatLevelSource;
    }
    private static int run(CommandSourceStack src,BlockPos ground,boolean rotate) {
        if(!permitted(src)){src.sendFailure(c("只允许已启用的单人创造超平坦主世界，且必须玩家手动执行。"));return 0;}
        var server=src.getServer();var l=src.getLevel();var p=(ServerPlayer)src.getEntity();
        if(trials.containsKey(server)){src.sendFailure(c("上一台车还在测试。"));return 0;}
        if(p.distanceToSqr(Vec3.atCenterOf(ground))>26*26){src.sendFailure(c("测试位必须在玩家 26 格内。"));return 0;}
        var container=SubLevelContainer.getContainer(l);
        if(container==null){src.sendFailure(c("当前世界没有 Sable 容器。"));return 0;}
        if(!TREAD&&container.getAllSubLevels().stream().anyMatch(x->owned(x,p))){src.sendFailure(c("已加载一台你的原型，请先检查 /godone_sable_cart inspect；不堆第二台。"));return 0;}
        var a=WagonBodyLayout.plan(rotate);var base=ground.above(3);
        var states=new LinkedHashMap<BlockPos,BlockState>();
        a.frame().forEach((offset,material)->{
            if(TREAD&&material==WagonBodyLayout.Material.SHAFT){
                states.put(at(base,new WagonBodyLayout.Cell(offset.x(),1,offset.z())),state(material));
                return;
            }
            states.put(at(base,offset),state(material));
        });
        var cogs=new LinkedHashMap<BlockPos,BlockState>();
        var treadCells=new LinkedHashMap<BlockPos,BlockState>();
        if(rotate){
            var gear=BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("create:large_cogwheel"));
            if(gear.isEmpty()||!gear.get().defaultBlockState().hasProperty(BlockStateProperties.AXIS)){
                src.sendFailure(c("现有 Create 未找到 large_cogwheel 的轴属性；可以改用 body 验车架。"));return 0;
            }
            var bs=gear.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
            for(var ax:a.axles()){
                var cog=at(base,ax.cog());
                if(TREAD){
                    boolean left=ax.cog().x()<0;
                    if(TILED){
                        var tread=BuiltInRegistries.BLOCK.getOptional(WagonTreadCellBlock.ID).orElseThrow();
                        for(var cell:WagonWheelTreadLayout.partitionYZ(left))
                           treadCells.put(cog.offset(left?-1:1,cell.y(),cell.z()),WagonTreadCellBlock.state(tread,!left,cell.y(),cell.z()));
                    }else{
                        var tread=BuiltInRegistries.BLOCK.getOptional(left?WagonTreadBlock.LEFT:WagonTreadBlock.RIGHT)
                            .orElseThrow(()->new IllegalStateException("Godone tread block missing"));
                        treadCells.put(cog,tread.defaultBlockState());
                        cog=cog.offset(left?-1:1,0,0);
                    }
                }
                cogs.put(cog,bs);
            }
        }
        var written=new LinkedHashMap<BlockPos,BlockState>();
        boolean assemblyStarted=false;
        try{
            guard(l,container,ground,base,states,cogs);
            if(TREAD){temporaryContainers.put(server,container);temporaryParts.put(server,new ArrayList<>());}
            for(var cells:List.of(states,cogs,treadCells))for(var entry:cells.entrySet()){
                if(!l.setBlock(entry.getKey(),entry.getValue(),Block.UPDATE_ALL))throw new IllegalStateException("World refused "+entry.getKey());
                written.put(entry.getKey(),entry.getValue());
            }
            var sample=cogs.isEmpty()?null:cogs.entrySet().iterator().next();
            var outline=sample==null?null:sample.getValue().getShape(l,sample.getKey());
            var collider=sample==null?null:sample.getValue().getCollisionShape(l,sample.getKey());
            LogUtils.getLogger().info("GODONE_SABLE_CART_GEAR axis=X block={} outline_voxels={} collision_voxels={} full_collision_box={} no_aeronautics=true",
                sample==null?"none":BuiltInRegistries.BLOCK.getKey(sample.getValue().getBlock()),outline==null?0:outline.toAabbs().size(),
                collider==null?0:collider.toAabbs().size(), collider!=null&&!collider.isEmpty()&&Block.isShapeFullBlock(collider));
            assemblyStarted=true;
            var frame=SubLevelAssemblyHelper.assembleBlocks(l,base,states.keySet(),BoundingBox3i.from(states.keySet()));
            if(frame==null||frame.isRemoved())throw new IllegalStateException("Sable refused frame assembly");
            frame.setName("Godone cargo body • "+p.getName().getString());
            var tag=frame.getUserDataTag();
            if(tag==null)tag=new CompoundTag();
            if(TREAD){tag.putBoolean(EXPERIMENT,true);frame.setUserDataTag(tag);temporaryParts.get(server).add(frame);}
            var data=new CompoundTag(); data.putString("version",VERSION);data.putUUID("owner",p.getUUID());data.putBoolean("has_cogs",rotate);
            var anchors=new CompoundTag();
            for(var entry:a.mounts().entrySet()){
                var off=entry.getValue();anchors.putIntArray(entry.getKey(),new int[]{off.x(),off.y(),off.z()});
            }
            data.put("mounts",anchors);tag.put(TAG,data);frame.setUserDataTag(tag);
            var frameCenter=frame.getPlot().getCenterBlock();
            for(var entry:states.entrySet()){
                var offset=entry.getKey().subtract(base);
                var remap=frameCenter.offset(offset);
                if(!l.getBlockState(remap).equals(entry.getValue()))
                    throw new IllegalStateException("frame block readback mismatch at "+offset);
                if(entry.getValue().is(Blocks.BARREL) && !(l.getBlockEntity(remap) instanceof BarrelBlockEntity))
                    throw new IllegalStateException("cargo block entity did not move");
                if(!l.getBlockState(entry.getKey()).isAir())
                    throw new IllegalStateException("frame left original block behind");
            }
            var wheels=new ArrayList<Wheel>();var pie=container.physicsSystem().getPipeline();
            for(var axle:a.axles()){
                var tyre=at(base,axle.cog());
                boolean left=axle.cog().x()<0;
                var cog=TREAD&&!TILED?tyre.offset(left?-1:1,0,0):tyre;
                var wheelCells=new ArrayList<BlockPos>();wheelCells.add(cog);
                if(TREAD){
                    if(TILED){
                        for(var cell:WagonWheelTreadLayout.partitionYZ(left))
                            wheelCells.add(cog.offset(left?-1:1,cell.y(),cell.z()));
                    }else wheelCells.add(tyre);
                }
                var wheel=SubLevelAssemblyHelper.assembleBlocks(l,cog,wheelCells,BoundingBox3i.from(wheelCells));
                if(TREAD&&wheel!=null){
                    var tagWheel=wheel.getUserDataTag();if(tagWheel==null)tagWheel=new CompoundTag();
                    tagWheel.putBoolean(EXPERIMENT,true);wheel.setUserDataTag(tagWheel);temporaryParts.get(server).add(wheel);
                    for(var from:wheelCells)if(!from.equals(cog))
                        if(!l.getBlockState(wheel.getPlot().getCenterBlock().offset(from.subtract(cog))).equals(treadCells.get(from)))
                            throw new IllegalStateException("Godone tread cell did not move with the real cog");
                }
                if(wheel==null||!l.getBlockState(wheel.getPlot().getCenterBlock()).equals(cogs.get(cog)))throw new IllegalStateException("cog plot readback failed "+axle.id());
                wheel.setName("Godone independent cog • "+axle.id());
                var wTag=wheel.getUserDataTag();if(wTag==null)wTag=new CompoundTag();wTag.putUUID("wagon_frame_owner",frame.getUniqueId());wTag.putString("axle",axle.id());wheel.setUserDataTag(wTag);
                var joint=new Vec3(base.getX()+axle.anchorX(),base.getY()+.5,base.getZ()+axle.cog().z()+.5);
                var localFrame=frame.logicalPose().transformPositionInverse(joint);var localWheel=wheel.logicalPose().transformPositionInverse(joint);
                var cfg=new RotaryConstraintConfiguration(j(localFrame),j(localWheel),new Vector3d(1,0,0),new Vector3d(1,0,0));
                var hinge=pie.addConstraint(frame,wheel,cfg);
                if(hinge==null||!hinge.isValid())throw new IllegalStateException("native Sable hinge not valid "+axle.id());
                // Only suppress the wheel-versus-own-frame contact at the axle seam, never world collision.
                hinge.setContactsEnabled(false);
                BlockPos treadPlot=null;WagonTreadBlock.GroundContact contact=null;
                if(TREAD&&TORQUE_ROLL){
                    contact=new WagonTreadBlock.GroundContact(ground);
                    for(var from:wheelCells)if(!from.equals(cog)){
                        treadPlot=wheel.getPlot().getCenterBlock().offset(from.subtract(cog));
                        WagonTreadBlock.watch(treadPlot,contact);
                        observedTreads.computeIfAbsent(server, ignored->new ArrayList<>()).add(treadPlot);
                    }
                }
                wheels.add(new Wheel(wheel.getUniqueId(),localFrame,localWheel,hinge,treadPlot,contact));
                data.putUUID(axle.id(),wheel.getUniqueId());
            }
            frame.setUserDataTag(tag);
            if(TREAD) {
                if(TORQUE_ROLL)traction.put(server,new TractionAudit());
                else rollMetrics.put(server,new RollMetrics(new double[4],new double[4],new double[4],new double[4],new Vec3[1],new boolean[4]));
            }
            var spread=readMount(frame,"drawbar_left").distanceTo(readMount(frame,"drawbar_right"));
            var v=frame.logicalPose().position();
            trials.put(server,new Trial(p.getUUID(),l,frame.getUniqueId(),List.copyOf(wheels),server.getTickCount(),v.y(),
                ground.getY()+1,spread,collider==null||collider.isEmpty()?Double.NaN:collider.bounds().minY));
            src.sendSuccess(()->c("Sable 原生车架已落入子世界，4齿轮分体仅在 build 模式。等待重力接触及转轴回读。ID："+frame.getUniqueId()),false);
            LogUtils.getLogger().info("GODONE_SABLE_CART_ASSEMBLED body={} block_readback={} barrels=2 independent_cogs={} no_teleport_or_engine=true",
                frame.getUniqueId(),states.size(),wheels.size());
            return Command.SINGLE_SUCCESS;
        }catch(RuntimeException ex){
            if(TREAD)clearTrial(server);
            if(TREAD||!assemblyStarted)for(var entry:written.entrySet())if(l.getBlockState(entry.getKey()).equals(entry.getValue()))l.removeBlock(entry.getKey(),false);
            src.sendFailure(c("原型停止："+ex.getMessage()+(assemblyStarted?"（原块或子世界可能仍在；不要叠新车。）":"（此次放置已回退。）")));
            LogUtils.getLogger().warn("GODONE_SABLE_CART_ABORT no_ground_fill=true",ex);return 0;
        }
    }
    // Development proof site search: exact same guard as the real command; no block writes.
    static Optional<BlockPos> proofSite(ServerPlayer p) {
        var l=p.serverLevel();var c=SubLevelContainer.getContainer(l);
        if(c==null)return Optional.empty();
        BlockPos me=p.blockPosition();
        for(int[] d:TREAD?new int[][]{{-20,-13},{-21,-11},{-22,-7},{15,-8},{16,6},{14,0},{-16,-7}}:new int[][]{{-21,1},{-21,8},{-22,-7},{-20,14},{-22,1},{-16,11},{-17,-10},{-13,13}}){
            int x=me.getX()+d[0],z=me.getZ()+d[1];
            var chunk=l.getChunkSource().getChunkNow(x>>4,z>>4);
            if(chunk==null)continue;
            int knownTop=chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,x&15,z&15);
            var g=new BlockPos(x,knownTop,z);
            if(p.distanceToSqr(Vec3.atCenterOf(g))>26*26)continue;
            try {
                guard(l,c,g,g.above(3),Map.of(),Map.of());
                LogUtils.getLogger().info("GODONE_SABLE_CART_QA_BAY_ACCEPTED {} far_from_road=true",g.toShortString());
                return Optional.of(g);
            } catch(IllegalStateException ex) {
                LogUtils.getLogger().info("GODONE_SABLE_CART_QA_BAY_REJECTED {}: {}",g.toShortString(),ex.getMessage());
            }
        }
        return Optional.empty();
    }
    private static BlockState state(WagonBodyLayout.Material p){
        return switch(p){
            case FRAME->Blocks.SPRUCE_PLANKS.defaultBlockState();
            case RAIL->Blocks.SPRUCE_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
            case SHAFT->Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
            case BARREL->Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING,Direction.UP);
        };
    }
    private static void guard(ServerLevel l,ServerSubLevelContainer container,BlockPos g,BlockPos base,
                              Map<BlockPos,BlockState> states,Map<BlockPos,BlockState> cogs){
        if(base.getY()+4>=l.getMaxBuildHeight())throw new IllegalStateException("not enough vertical room");
        var bound=new AABB(g.getX()-4,g.getY()+1,g.getZ()-6,g.getX()+5,base.getY()+5,g.getZ()+5);
        if(!l.getEntities((net.minecraft.world.entity.Entity)null,bound).isEmpty())
            throw new IllegalStateException("player, animal or item inside the test bay");
        for(int dx=-4;dx<=4;dx++)for(int dz=-6;dz<=4;dz++){
            var pad=g.offset(dx,0,dz);
            if(!l.getWorldBorder().isWithinBounds(pad))throw new IllegalStateException("outside world border "+pad.toShortString());
            if(container.inBounds(pad))throw new IllegalStateException("Sable storage plot "+pad.toShortString());
            if(dev.realwalkers.city.FlatTerritoryState.ownerAt(l.getServer(),pad.getX(),pad.getZ())!=null)
                throw new IllegalStateException("inside existing village claim "+pad.toShortString());
            var ch=l.getChunkSource().getChunkNow(pad.getX()>>4,pad.getZ()>>4);
            if(ch==null)throw new IllegalStateException("unloaded chunk "+pad.toShortString());
            if(ch.getAllReferences().values().stream().anyMatch(refs->!refs.isEmpty())||ch.getAllStarts().values().stream().anyMatch(s->s.isValid()))
                throw new IllegalStateException("protected structure "+pad.toShortString());
            if(!(ch.getBlockState(pad).is(Blocks.GRASS_BLOCK)||ch.getBlockState(pad).is(Blocks.STONE)||ch.getBlockState(pad).is(Blocks.SMOOTH_STONE)))
                throw new IllegalStateException("terrain "+pad.toShortString()+": "+ch.getBlockState(pad));
            for(int y=1;y<=7;y++){
                var a=pad.above(y);
                if(!ch.getBlockState(a).isAir()||ch.getBlockEntity(a)!=null)throw new IllegalStateException("occupied test volume: "+a.toShortString());
            }
        }
        if(states.keySet().stream().anyMatch(cogs::containsKey))throw new IllegalStateException("invalid source arrangement");
    }
    private static boolean owned(ServerSubLevel s,Player p){
        var tag=s.getUserDataTag();return tag!=null&&VERSION.equals(tag.getCompound(TAG).getString("version"))&&
            tag.getCompound(TAG).hasUUID("owner")&&tag.getCompound(TAG).getUUID("owner").equals(p.getUUID());
    }
    private static Vec3 readMount(ServerSubLevel s,String key){
        var n=s.getUserDataTag().getCompound(TAG).getCompound("mounts").getIntArray(key);
        if(n.length!=3)throw new IllegalStateException("invalid mount metadata: "+key);
        return s.logicalPose().transformPosition(Vec3.atCenterOf(s.getPlot().getCenterBlock().offset(n[0],n[1],n[2])));
    }
    private static int inspect(CommandSourceStack src){
        if(!permitted(src))return 0;
        var p=(ServerPlayer)src.getEntity();var sc=SubLevelContainer.getContainer(src.getLevel());if(sc==null)return 0;
        for(var s:sc.getAllSubLevels())if(owned(s,p)){
            var data=s.getUserDataTag().getCompound(TAG);
            src.sendSuccess(()->c("刚体 "+s.getUniqueId()+" | 左牵引 "+readMount(s,"drawbar_left")+" | 右牵引 "+readMount(s,"drawbar_right")
                +" | 货桶 "+readMount(s,"cargo_forward")+" / "+readMount(s,"cargo_rear")+" | 齿轮元数据="+data.getBoolean("has_cogs")
                +"；活动约束是否跨重进仍需实测。"),false);
            return Command.SINGLE_SUCCESS;
        }
        src.sendFailure(c("附近没有已加载的你的原型；不会主动加载区块。"));return 0;
    }
    private static void measureTorque(Trial job,ServerSubLevelContainer c,ServerSubLevel body,MinecraftServer server,int age){
        var result=traction.get(server);if(result==null)return;
        var system=c.physicsSystem();var hub=system.getPhysicsHandle(body);if(hub==null)return;
        var pose=body.logicalPose();
        var axis=new Vector3d(1,0,0);pose.orientation().transform(axis);
        var orientationUp=new Vector3d(0,1,0);pose.orientation().transform(orientationUp);
        var velocity=hub.getLinearVelocity();var spin=hub.getAngularVelocity();
        var reaction=new Vector3d();var pos=v(pose.position());var intended=new Vector3d(0,0,-1);pose.orientation().transform(intended);intended.y=0;intended.normalize();
        if(age==46){result.landStart[0]=pos;result.forward[0]=v(intended);}
        double ahead=velocity.dot(intended),side=velocity.dot(axis);
        double distance=result.landStart[0]==null?0:pos.subtract(result.landStart[0]).dot(result.forward[0]);
        int hits=0,count=0;long[] touch=new long[4],other=new long[4];double[] axleY=new double[4];
        for(int i=0;i<job.wheels.size();i++){
            var wheel=job.wheels.get(i);
            if(!(c.getSubLevel(wheel.id) instanceof ServerSubLevel q)||!wheel.hinge.isValid())continue;
            var h=system.getPhysicsHandle(q);if(h==null||!h.isValid())continue;count++;
            var wp=q.logicalPose();
            var joint=wp.transformPosition(wheel.jointWheelPlot);axleY[i]=joint.y;
            var rel=new org.joml.Quaterniond(pose.orientation()).conjugate().mul(wp.orientation());
            var angle=Math.IEEEremainder(2*Math.atan2(rel.x(),rel.w()),2*Math.PI);
            var delta=result.known[i]?Math.IEEEremainder(angle-result.previousAngle[i],2*Math.PI):0;
            result.known[i]=true;result.previousAngle[i]=angle;
            var relativeRate=h.getAngularVelocity().dot(axis)-spin.dot(axis);
            if(wheel.contact!=null){touch[i]=wheel.contact.floor.sum();other[i]=wheel.contact.other.sum();}
            if(touch[i]>0)hits++;
            if(age<=9&&joint.y-job.groundY>1.06){result.airRotation[i]+=delta;
                if(age<=5)h.applyTorqueImpulse(new Vector3d(axis).mul(.12*q.getMassTracker().getMass()));
            }
            if(age>=46&&age<=113){
                result.drivenRotation[i]+=delta;
                result.peakAngularSpeed[i]=Math.max(result.peakAngularSpeed[i],Math.abs(relativeRate));
                result.maximumJoint=Math.max(result.maximumJoint,joint.distanceTo(pose.transformPosition(wheel.jointFramePlot)));
            }
            if(age>=46&&age<=100&&distance<1.4){
                double amount=WagonRollController.relativeImpulsePerMass(relativeRate,ahead,side,orientationUp.y)*q.getMassTracker().getMass();
                var onAxle=new Vector3d(axis).mul(amount);
                h.applyTorqueImpulse(onAxle);reaction.sub(onAxle);
            }
        }
        if(reaction.lengthSquared()>0)hub.applyTorqueImpulse(reaction);
        if(result.landStart[0]!=null&&age<=113){
            var offset=pos.subtract(result.landStart[0]);result.maxSide=Math.max(result.maxSide,offset.subtract(result.forward[0].scale(offset.dot(result.forward[0]))).horizontalDistance());
            result.minimumUp=Math.min(result.minimumUp,orientationUp.y);
        }
        if(age==12||age==42||age==60||age==80||age==100||age==113){
            LogUtils.getLogger().info("GODONE_SABLE_CART_TORQUE_SAMPLE tick={} body_xyz={} body_yaw_q={} axle_height={} ground_contacts={} other_contacts={} driver_forward_velocity={} forward_move={} axis_angles={}",
             age,pos,pose.orientation(),Arrays.toString(axleY),Arrays.toString(touch),Arrays.toString(other),ahead,distance,Arrays.toString(result.drivenRotation));
        }
        if(age==113){
            var min=Arrays.stream(result.drivenRotation).map(a->-a).min().orElse(0);var mean=Arrays.stream(result.drivenRotation).map(a->-a).average().orElse(0);
            double slip=Math.abs(distance-WagonWheelTreadLayout.RADIUS*mean)/Math.max(.1,WagonWheelTreadLayout.RADIUS*mean);
            boolean pass=WagonRollController.accepted(count,hits,min,distance,result.maxSide,slip,result.minimumUp,result.maximumJoint);
            LogUtils.getLogger().info("GODONE_SABLE_CART_TORQUE_RESULT rolling={} distance={} touches={} angles={} air={} peak_radps={} side={} slip={} up={} joint_error={} toggled_pose=false steering_proved=false horse_proved=false",
              pass,distance,Arrays.toString(touch),Arrays.toString(result.drivenRotation),Arrays.toString(result.airRotation),Arrays.toString(result.peakAngularSpeed),result.maxSide,slip,result.minimumUp,result.maximumJoint);
            trials.remove(server);
        }
    }

    private static void measureRolling(Trial job,ServerSubLevelContainer c,ServerSubLevel body,MinecraftServer server,int age) {
        var metrics=rollMetrics.get(server);if(metrics==null)return;
        var system=c.physicsSystem();var hub=system.getPhysicsHandle(body);if(hub==null)return;
        var framePose=body.logicalPose();var spinAxis=new Vector3d(1,0,0);framePose.orientation().transform(spinAxis);
        var forward=new Vector3d(0,0,-1);framePose.orientation().transform(forward);forward.y=0;forward.normalize();
        var speed=hub.getLinearVelocity();int count=0;
        if(age==55)metrics.start[0]=v(framePose.position());
        for(int n=0;n<job.wheels.size();n++){
            var wheel=job.wheels.get(n);
            if(!(c.getSubLevel(wheel.id) instanceof ServerSubLevel q)||!wheel.hinge.isValid())continue;
            var h=system.getPhysicsHandle(q);
            if(h==null||!h.isValid())continue;
            count++;
            var qPose=q.logicalPose();
            var relative=new org.joml.Quaterniond(framePose.orientation()).conjugate().mul(qPose.orientation());
            double angle=Math.IEEEremainder(2*Math.atan2(relative.x(),relative.w()),2*Math.PI);
            double delta=metrics.hasLast[n]?Math.IEEEremainder(angle-metrics.last[n],2*Math.PI):0;
            metrics.hasLast[n]=true;metrics.last[n]=angle;
            if(age<=10&&qPose.transformPosition(wheel.jointWheelPlot).y-job.groundY>1.05){
                metrics.air[n]+=delta;
                if(age<=5)h.applyTorqueImpulse(new Vector3d(spinAxis).mul(.12 * q.getMassTracker().getMass()));
            }
            if(age>=55&&age<=120){
                metrics.ground[n]+=delta;
                metrics.rate[n]=Math.max(metrics.rate[n],Math.abs(h.getAngularVelocity().dot(spinAxis)-hub.getAngularVelocity().dot(spinAxis)));
            }
        }
        if(age>=55&&age<=110&&speed.dot(forward)<.48&&Math.hypot(speed.x(),speed.z())<.72)
            hub.applyLinearImpulse(new Vector3d(forward).mul(.08*body.getMassTracker().getMass()));
        if(age==120){
            var d=metrics.start[0]==null?0:v(framePose.position()).subtract(metrics.start[0]).dot(v(forward));
            double a=Arrays.stream(metrics.air).map(Math::abs).min().orElse(0),g=Arrays.stream(metrics.ground).map(Math::abs).min().orElse(0);
            boolean rolling=count==4&&g>.12&&d>.24;
            LogUtils.getLogger().info("GODONE_SABLE_CART_ROLL_RESULT rolling={} cogs={} min_air_rad={} min_ground_rad={} forward_distance={} air={} ground={} native_rate={} steering_proved=false horse_proved=false",
                rolling,count,a,g,d,Arrays.toString(metrics.air),Arrays.toString(metrics.ground),Arrays.toString(metrics.rate));
            trials.remove(server);
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var server=e.getServer();var job=trials.get(server);if(job==null)return;
        int age=server.getTickCount()-job.startTick;
        if(!TREAD&&age!=40&&age!=80&&age!=125)return;
        var owner=server.getPlayerList().getPlayer(job.owner);
        var c=SubLevelContainer.getContainer(job.level);
        if(c==null||owner==null||!(c.getSubLevel(job.frame) instanceof ServerSubLevel f)||f.isRemoved()){
            trials.remove(server);return;
        }
        if(TREAD){
            if(TORQUE_ROLL)measureTorque(job,c,f,server,age);
            else measureRolling(job,c,f,server,age);
            return;
        }
        double separation=readMount(f,"drawbar_left").distanceTo(readMount(f,"drawbar_right"));
        double roundtrip=0.0, radial=0.0,relative=0.0;int valid=0,prev=0;
        for(var w:job.wheels){
            if(!(c.getSubLevel(w.id) instanceof ServerSubLevel q)||q.isRemoved()||!w.hinge.isValid())continue;
            valid++;
            var fPose=f.logicalPose();var qPose=q.logicalPose();
            var worldFrame=fPose.transformPosition(w.jointFramePlot);
            var worldWheel=qPose.transformPosition(w.jointWheelPlot);
            radial=Math.max(radial,worldWheel.distanceTo(worldFrame));
            roundtrip=Math.max(roundtrip,w.jointWheelPlot.distanceTo(qPose.transformPositionInverse(worldWheel)));
            var rot=new org.joml.Quaterniond(fPose.orientation()).conjugate().mul(qPose.orientation());
            relative=Math.max(relative,Math.abs(2*Math.atan2(rot.x(),rot.w())));
            if(age==80){
                // A single diagnostic torque pulse, no direct angular-position changes and no propulsion.
                var handle=c.physicsSystem().getPhysicsHandle(q);
                if(handle!=null&&handle.isValid()&&q.getMassTracker().getMass()>0){
                    var axis=new Vector3d(1,0,0);fPose.orientation().transform(axis);
                    handle.applyTorqueImpulse(axis.mul(Math.min(1.0,q.getMassTracker().getMass()*.20)));prev++;
                }
            }
        }
        var p=f.logicalPose().position();var v=c.physicsSystem().getPhysicsHandle(f);
        double vy=v==null?Double.NaN:v.getLinearVelocity().y();
        Vec3 left=readMount(f,"drawbar_left");var error=Math.abs(separation-job.baseSpread);
        var yDrop=job.startY-p.y();
        LogUtils.getLogger().info("GODONE_SABLE_CART_SAMPLE tick={} yDrop={} groundY={} bodyY={} vy={} cogs_valid={} joint_error={} inverse_error={} relative_spin_rad={} hitch_rigidity_error={} left_hitch={} torque_pulses={}",
            age,yDrop,job.groundY,p.y(),vy,valid,radial,roundtrip,relative,error,left,prev);
        if(age==125){
            boolean descent=yDrop>.4&&Double.isFinite(vy)&&Math.abs(vy)<.14&&error<1e-5&&
                p.y()>job.groundY-.5&&p.y()<job.startY-.4&&f.getMassTracker().getMass()>0;
            boolean wheelMotion=job.wheels.size()==4&&valid==4&&radial<.14&&roundtrip<.001&&relative>.03;
            trials.remove(server);
            owner.sendSystemMessage(c("车架下落与稳定回读："+descent+"；四独立齿轮约束/相对转动："+wheelMotion+"。未验证滚动、转向或马牵引。"));
            LogUtils.getLogger().info("GODONE_SABLE_CART_RESULT body_rest={} independent_cog_rotation={} traction_proved=false steering_proved=false",descent,wheelMotion);
        }
    }
}

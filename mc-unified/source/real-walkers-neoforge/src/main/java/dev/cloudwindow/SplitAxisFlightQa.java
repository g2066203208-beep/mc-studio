package dev.cloudwindow;

import angelgate.Gate;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.LoggerFactory;

/** Explicit fresh-world fixture for one genuine vertical connection. Never opens in an existing save. */
@EventBusSubscriber(modid="realwalkers")
public final class SplitAxisFlightQa {
    public static final String WORLD_NAME="QA X0 Two Worlds";
    static final boolean ENABLED=Boolean.getBoolean("nativecloud.splitAxisFlightQa");
    static final boolean PHYSICAL=Boolean.getBoolean("nativecloud.splitAxisPhysicalQa");
    static final boolean SIX_FACES=ENABLED&&PHYSICAL&&Boolean.getBoolean("nativecloud.splitAxisSixFacesQa");
    static final boolean WALKING_FIXTURE=SIX_FACES&&Boolean.getBoolean("nativecloud.splitAxisWalkQa");
    static final boolean MUTABLE_PLANE=PHYSICAL&&!SIX_FACES&&Boolean.getBoolean("nativecloud.splitAxisAuthoritativeControlQa");
    static final int MAX_SEAM=8;
    static final boolean REQUIRE_CLIENT_READY=PHYSICAL&&Boolean.getBoolean("nativecloud.splitAxisRequireClientReadyQa");
    static final boolean MOBS=PHYSICAL&&Boolean.getBoolean("nativecloud.splitAxisMobQa");
    private static final boolean MOB_FIXTURE=MOBS&&Boolean.getBoolean("nativecloud.splitAxisMobFixtureQa");
    static final int CUBE_Z=26, CUBE_RISE=8;
    private static final int NETHER_FACE_Z=SIX_FACES
        ?net.minecraft.util.Mth.clamp(Integer.getInteger("nativecloud.splitAxisNetherFaceZQa",CUBE_Z),-64,64):CUBE_Z;
    static WindowGeometry.V cubeCenter(int x,int floor,boolean nether){
        return new WindowGeometry.V(x,floor+CUBE_RISE,nether?NETHER_FACE_Z:CUBE_Z);
    }
    static final int WIDTH=10, FIRST=-5;
    private static final int TARGET_Y=SIX_FACES
        ?net.minecraft.util.Mth.clamp(Integer.getInteger("nativecloud.splitAxisNetherFloorQa",56),24,104):56;
    private static final int RUN_TICKS=SIX_FACES?14400:3600;
    private static final TicketType<UUID> TICKET=TicketType.create("realwalkers_split_axis",UUID::compareTo,RUN_TICKS+200);
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("portal_x0_flight");
    private static Run run;
    static View client;
    private static final class Run {
        final UUID player,ticket=UUID.randomUUID(),control=UUID.randomUUID();
        UUID scene=UUID.randomUUID();
        final ServerLevel origin,nether;
        final int floor,opened;
        AxisSeamLink link;
        int seamX,requestedX;
        boolean planeDirty;
        int changedAt=-100;
        final SplitAxisMobFixture mobs=new SplitAxisMobFixture();
        int pieces;
        boolean ready,padReady;
        final java.util.LinkedHashMap<BlockPos,Integer> remoteDeltas=new java.util.LinkedHashMap<>();
        boolean remoteOverflow;
        void resetScene(){
            scene=UUID.randomUUID();pieces=0;ready=false;remoteDeltas.clear();remoteOverflow=false;
        }
        PairedFaces.Pair faces=new PairedFaces.Pair(0,0);
        net.minecraft.world.phys.Vec3 previous;
        long lastBreak=-100;
        long lastCross=-100;
        int lastBlockedReport=-100;
        Run(ServerPlayer p,ServerLevel target,int floor){
            player=p.getUUID();origin=p.serverLevel();nether=target;this.floor=floor;opened=p.server.getTickCount();
            setPlane(0);
        }
        void setPlane(int x){
            seamX=x;
            link=new AxisSeamLink(origin.dimension(),nether.dimension(),
                new AxisSeamGrid(new AxisSeamGrid.GridAnchor(x,floor,0),
                new AxisSeamGrid.GridAnchor(x,TARGET_Y,NETHER_FACE_Z-CUBE_Z),true,.14));
        }
    }

    record View(UUID session,UUID control,int sourceGround,int targetGround,int seamX,boolean open,int faceMask) implements CustomPacketPayload {
        private static final Type<View> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","split_axis_qa"));
        private static final StreamCodec<RegistryFriendlyByteBuf,View> CODEC=StreamCodec.of(
            (b,v)->{b.writeUUID(v.session);b.writeUUID(v.control);b.writeVarInt(v.sourceGround);b.writeVarInt(v.targetGround);b.writeVarInt(v.seamX);b.writeBoolean(v.open);b.writeByte(v.faceMask+1);},
            b->new View(b.readUUID(),b.readUUID(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readUnsignedByte()-1));
        @Override public Type<View> type(){return TYPE;}
    }

    record ShiftPlane(UUID control,int x) implements CustomPacketPayload {
        private static final Type<ShiftPlane> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","split_axis_move"));
        private static final StreamCodec<RegistryFriendlyByteBuf,ShiftPlane> CODEC=StreamCodec.of(
            (b,v)->{b.writeUUID(v.control);b.writeVarInt(v.x);},
            b->new ShiftPlane(b.readUUID(),b.readVarInt()));
        @Override public Type<ShiftPlane> type(){return TYPE;}
    }
    record OpenFace(UUID control) implements CustomPacketPayload {
        static final Type<OpenFace> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","split_axis_open_face"));
        private static final StreamCodec<RegistryFriendlyByteBuf,OpenFace> CODEC=StreamCodec.of(
            (b,v)->b.writeUUID(v.control),b->new OpenFace(b.readUUID()));
        @Override public Type<OpenFace> type(){return TYPE;}
    }
    @SubscribeEvent public static void registerNetwork(RegisterPayloadHandlersEvent e){
        var registrar=e.registrar("2").optional();
        registrar.playToClient(View.TYPE,View.CODEC,(view,ctx)->ctx.enqueueWork(()->{
            if(ENABLED)client=view.open()?view:null;
        }));
        registrar.playToServer(OpenFace.TYPE,OpenFace.CODEC,(request,ctx)->ctx.enqueueWork(()->{
            var s=run;
            if(!SIX_FACES||s==null||!(ctx.player() instanceof ServerPlayer p)||!s.player.equals(p.getUUID())
                ||!s.control.equals(request.control())||!Gate.angel(p)||!p.isAlive()||p.isSpectator())return;
            boolean nether=p.serverLevel()==s.nether;
            if(!nether&&p.serverLevel()!=s.origin)return;
            long now=p.serverLevel().getGameTime();
            if(now-s.lastBreak<4)return;
            s.lastBreak=now;
            var eye=p.getEyePosition();
            var direction=p.getLookAngle();
            double reach=Math.min(6.0,p.blockInteractionRange());
            var hit=PairedFaces.enter(cubeCenter(s.seamX,nether?TARGET_Y:s.floor,nether),NativeCloud.vec(eye),
                NativeCloud.vec(direction),reach,PairedFaces.ALL);
            if(hit==null)return;
            var line=p.serverLevel().clip(new net.minecraft.world.level.ClipContext(eye,eye.add(direction.scale(hit.time())),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,p));
            if(line.getType()!=net.minecraft.world.phys.HitResult.Type.MISS)return;
            var next=s.faces.open(nether,hit.face());
            if(next.equals(s.faces))return;
            s.faces=next;
            publishView(s,p,nether,true);
            LOG.info("X0_FACE_OPEN source={} face={} targetFace={} mainMask={} netherMask={}",p.level().dimension().location(),
                hit.face(),PairedFaces.opposite(hit.face()),next.main(),next.nether());
        }));
        registrar.playToServer(ShiftPlane.TYPE,ShiftPlane.CODEC,(change,ctx)->ctx.enqueueWork(()->{
            var s=run;
            if(!MUTABLE_PLANE||s==null||!(ctx.player() instanceof ServerPlayer p)||!s.player.equals(p.getUUID())
              ||!s.control.equals(change.control())||change.x()<-MAX_SEAM||change.x()>MAX_SEAM)return;
            s.requestedX=change.x();
            s.planeDirty=s.requestedX!=s.seamX;
        }));
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent event){
        if(!ENABLED)return;
        event.getDispatcher().register(Commands.literal("qasplitaxis").requires(s->s.hasPermission(2)).executes(ctx->{
            var p=ctx.getSource().getPlayerOrException();
            var server=p.server;
            if(!server.isSingleplayer()||!WORLD_NAME.equals(server.getWorldData().getLevelName())||run!=null)return 0;
            if(p.serverLevel()!=server.overworld()){
                // A failed client handoff can leave only this QA avatar in the Nether.
                // Recover before recording, never as part of the crossing under test.
                if(p.serverLevel().dimension()!=Level.NETHER)return 0;
                var origin=server.overworld();
                var safe=origin.getSharedSpawnPos();
                p.teleportTo(origin,safe.getX()+.5,safe.getY()+2,safe.getZ()+.5,p.getYRot(),p.getXRot());
                LOG.info("X0_AXIS_RECOVERED returned QA avatar after a prior failure; issue test command again");
                return 1;
            }
            var nether=server.getLevel(Level.NETHER);
            if(nether==null)return 0;
            // Bounded course through the actual surface; one edge of the lowered
            // Heaven floor is visible alongside the X=0 flight line.
            // Never sample the test pad or the previous run raises its own baseline.
            int natural=server.overworld().getHeight(Heightmap.Types.WORLD_SURFACE,-8,30);
            int floor=PHYSICAL?net.minecraft.util.Mth.clamp(
                Integer.getInteger("nativecloud.splitAxisGroundYQa",74),
                server.overworld().getMinBuildHeight()+8,server.overworld().getMaxBuildHeight()-24):natural;
            if(WALKING_FIXTURE&&!prepareWalkway(server.overworld(),nether,floor,ctx.getSource()))return 0;
            for(int z=-32;z<=39;z++)for(int x=-3;x<0;x++){
                var b=new BlockPos(x,floor-1,z);
                if(p.serverLevel().getBlockState(b).isAir())p.serverLevel().setBlockAndUpdate(b,Gate.CLOUD_BLOCK.get().defaultBlockState());
            }
            var s=new Run(p,nether,floor);
            for(int z=FIRST;z<FIRST+WIDTH;z++)for(int x=MUTABLE_PLANE?FIRST-1:FIRST;x<FIRST+WIDTH;x++)
                {
                    nether.getChunkSource().addRegionTicket(TICKET,new ChunkPos(x,z),1,s.ticket);
                    if(PHYSICAL)s.origin.getChunkSource().addRegionTicket(TICKET,new ChunkPos(x,z),1,s.ticket);
                }
            run=s;
            if(PHYSICAL){
                placementPad(s.origin,s.floor+3,-7,-1);
                // Destination pad is planted only after the Nether chunk exists.
                if(p.getInventory().getItem(0).isEmpty())p.getInventory().setItem(0,new ItemStack(Items.GOLD_BLOCK,8));
            }
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying=!WALKING_FIXTURE;
            p.getAbilities().setFlyingSpeed(0.010f);
            p.onUpdateAbilities();
            if(SIX_FACES){
                double feet=WALKING_FIXTURE?floor+CUBE_RISE-2:floor+CUBE_RISE-p.getEyeHeight();
                p.teleportTo(s.origin,-5.5,feet,CUBE_Z,-90,0);
            }else p.teleportTo(s.origin,-0.35,floor+5,30,180,8);
            LOG.info("X0_AXIS_START trueSource={} trueDestination={} seamX=0 floorY={} targetBaseY={} awaitVisual=true",
                s.origin.dimension().location(),nether.dimension().location(),floor,TARGET_Y);
            if(SIX_FACES)LOG.info("X0_FACE_FIXTURE sourceZ={} destinationZ={} runTicks={}",CUBE_Z,NETHER_FACE_Z,RUN_TICKS);
            return 1;
        }));
    }

    /** Test path in the existing authorized world only; never carve into either dimension. */
    private static boolean prepareWalkway(ServerLevel source,ServerLevel target,int floor,
            net.minecraft.commands.CommandSourceStack command){
        for(boolean remote:new boolean[]{false,true}){
            var world=remote?target:source;
            int y=(remote?TARGET_Y:floor)+CUBE_RISE-3;
            int z=remote?NETHER_FACE_Z:CUBE_Z;
            for(int x=remote?0:-8;x<=(remote?8:-1);x++)for(int dz=-1;dz<=0;dz++){
                var at=new BlockPos(x,y,z+dz);
                // QA command loads only these bounded path columns before checking existing blocks.
                world.getChunkAt(at);
                var base=world.getBlockState(at);
                if((!base.isAir()&&!base.isCollisionShapeFullBlock(world,at))||
                    !world.isEmptyBlock(at.above())||!world.isEmptyBlock(at.above(2))){
                    command.sendFailure(net.minecraft.network.chat.Component.literal("Walk fixture blocked at "+world.dimension().location()+" "+at));
                    LOG.warn("X0_WALK_FIXTURE_BLOCKED dimension={} at={}",world.dimension().location(),at);
                    return false;
                }
            }
        }
        for(boolean remote:new boolean[]{false,true}){
            var world=remote?target:source;
            int y=(remote?TARGET_Y:floor)+CUBE_RISE-3;
            int z=remote?NETHER_FACE_Z:CUBE_Z;
            for(int x=remote?0:-8;x<=(remote?8:-1);x++)for(int dz=-1;dz<=0;dz++){
                var at=new BlockPos(x,y,z+dz);
                if(world.getBlockState(at).isAir())world.setBlockAndUpdate(at,Blocks.POLISHED_ANDESITE.defaultBlockState());
            }
        }
        LOG.info("X0_WALK_FIXTURE built bounded aligned paths; no excavation");
        return true;
    }

    private static void placementPad(ServerLevel level,int y,int fromX,int toX){
        for(int x=fromX;x<=toX;x++)for(int z=29;z<=31;z++){
            var at=new BlockPos(x,y,z);
            if(level.getBlockState(at).isAir())level.setBlockAndUpdate(at,Blocks.POLISHED_ANDESITE.defaultBlockState());
        }
    }
    private static void tryMobs(Run s,ServerLevel level,boolean forward,int anchor){
        var box=new AABB(s.seamX-.75,anchor-16,-68,s.seamX+.75,anchor+24,50);
        int count=0;
        for(Mob entity:level.getEntitiesOfClass(Mob.class,box)){
            if(!s.link.grid().crossed(forward,entity.xo,entity.getX()))continue;
            if(count++==8)break;
            var r=s.link.prepare(level.getServer(),entity);
            if(r.check()!=AxisSeamLink.Check.READY)continue;
            var t=r.target();
            var id=entity.getUUID();
            var type=entity.getType();
            var moved=entity.changeDimension(new DimensionTransition(t.level(),t.position(),entity.getDeltaMovement(),
                entity.getYRot(),entity.getXRot(),DimensionTransition.DO_NOTHING));
            if(moved!=null&&moved.level()==t.level()){
                if(MOB_FIXTURE&&moved instanceof Mob living)s.mobs.arrived(level,t.level(),living,id);
                LOG.info("X0_REAL_MOB type={} uuid={} retainedUuid={} {} -> {} pos={}",
                    type,id,id.equals(moved.getUUID()),level.dimension().location(),t.level().dimension().location(),moved.position());
            }
        }
    }

    /** Subscribe only the real opposite dimension of the one authorized paired test. */
    static void destinationBlockChanged(ServerLevel level,BlockPos pos,net.minecraft.world.level.block.state.BlockState state){
        var s=run;
        if(!SIX_FACES||s==null||s.pieces==0)return;
        var p=level.getServer().getPlayerList().getPlayer(s.player);
        if(p==null||(p.serverLevel()!=s.origin&&p.serverLevel()!=s.nether))return;
        boolean targetNether=p.serverLevel()==s.origin;
        if(level!=(targetNether?s.nether:s.origin))return;
        int x=pos.getX()>>4,z=pos.getZ()>>4,anchor=targetNether?TARGET_Y:s.floor;
        if(!HeavenReturnWindow.contains(FIRST+(s.seamX>>4),x,WIDTH)||
            !HeavenReturnWindow.contains(FIRST,z,WIDTH)||Math.abs((pos.getY()>>4)-(anchor>>4))>1)return;
        if(s.remoteDeltas.size()>=192&&!s.remoteDeltas.containsKey(pos)){s.remoteOverflow=true;return;}
        s.remoteDeltas.put(pos.immutable(),net.minecraft.world.level.block.Block.getId(state));
    }

    static void acknowledge(ServerPlayer player,ScenePackets.Ready ready){
        var s=run;
        if(s!=null&&s.player.equals(player.getUUID())&&s.scene.equals(ready.gate())){
            s.ready=true;
            LOG.info("X0_AXIS_TARGET_READY {} actual chunks; visual proof remains separate", WIDTH*WIDTH);
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var s=run;
        if(s==null)return;
        var server=event.getServer();
        var p=server.getPlayerList().getPlayer(s.player);
        int elapsed=server.getTickCount()-s.opened;
        if(p==null||(p.serverLevel()!=s.origin&&(!PHYSICAL||p.serverLevel()!=s.nether))||elapsed>RUN_TICKS){
            for(int z=FIRST;z<FIRST+WIDTH;z++)for(int x=MUTABLE_PLANE?FIRST-1:FIRST;x<FIRST+WIDTH;x++)
               {
                   s.nether.getChunkSource().removeRegionTicket(TICKET,new ChunkPos(x,z),1,s.ticket);
                   if(PHYSICAL)s.origin.getChunkSource().removeRegionTicket(TICKET,new ChunkPos(x,z),1,s.ticket);
               }
            if(p!=null){
                publishView(s,p,p.serverLevel()==s.nether,false);
                p.getAbilities().setFlyingSpeed(0.05f);
                p.onUpdateAbilities();
            }
            run=null;
            return;
        }
        if(MUTABLE_PLANE&&s.planeDirty&&elapsed-s.changedAt>=4
           && planeChunksReady(s.origin,s.requestedX,p.blockPosition().getZ())&&planeChunksReady(s.nether,s.requestedX,p.blockPosition().getZ())){
            int old=s.seamX;
            s.setPlane(s.requestedX);
            s.changedAt=elapsed;
            s.planeDirty=false;
            if((old>>4)!=(s.seamX>>4)){
                s.resetScene();
            }
            LOG.info("X0_AUTHORITY_PLANE oldX={} realX={} firstChunkX={} actualRangeWidth={}",
               old,s.seamX,FIRST+(s.seamX>>4),WIDTH);
        }
        boolean onNether=p.serverLevel()==s.nether;
        var target=onNether?s.origin:s.nether;
        int leaveAnchor=onNether?TARGET_Y:s.floor, arriveAnchor=onNether?s.floor:TARGET_Y;
        if(PHYSICAL&&!s.padReady&&s.nether.getChunkSource().getChunkNow(0,1)!=null){
            placementPad(s.nether,TARGET_Y+3,1,7);
            s.padReady=true;
        }
        if(MOBS&&!SIX_FACES){
            if(MOB_FIXTURE&&s.padReady)s.mobs.tick(s.origin,s.nether,s.link,s.floor);
            tryMobs(s,s.origin,true,s.floor);
            tryMobs(s,s.nether,false,TARGET_Y);
        }
        if(SIX_FACES&&NativeCloud.LIVE_BLOCK_QA){
            if(s.remoteOverflow){
                // Never authorize crossing using a preview whose change stream was truncated.
                s.resetScene();
                publishView(s,p,onNether,true);
                LOG.warn("X0_LIVE_BLOCK queue overflow; refreshing destination before crossing");
            }else if(s.ready&&!s.remoteDeltas.isEmpty()){
                for(var change:s.remoteDeltas.entrySet())PacketDistributor.sendToPlayer(p,
                    new ScenePackets.VisibleBlock(s.scene,target.dimension().location(),change.getKey(),change.getValue()));
                s.remoteDeltas.clear();
            }
        }
        if(SIX_FACES){
            var current=p.getEyePosition();
            var previous=s.previous;
            s.previous=current;
            if(previous!=null&&elapsed-s.lastCross>7){
                var delta=current.subtract(previous);
                var hit=delta.lengthSqr()<=64?PairedFaces.enter(cubeCenter(s.seamX,leaveAnchor,onNether),NativeCloud.vec(previous),
                    NativeCloud.vec(delta),1,s.faces.mask(onNether)):null;
                if(hit!=null){
                    // The grid supplies center alignment; the paired surface supplies the
                    // exact face-to-face offset also used by the destination camera.
                    var offset=PairedFaces.translation(cubeCenter(s.seamX,leaveAnchor,onNether),cubeCenter(s.seamX,leaveAnchor,onNether),hit.face());
                    var request=s.link.prepare(server,p,new net.minecraft.world.phys.Vec3(offset.x(),offset.y(),offset.z()));
                    if((!s.ready||request.check()!=AxisSeamLink.Check.READY)&&elapsed-s.lastBlockedReport>=20){
                        s.lastBlockedReport=elapsed;
                        LOG.info("X0_FACE_BLOCKED face={} target={} clientReady={} serverCheck={}",
                            hit.face(),target.dimension().location(),s.ready,request.check());
                    }
                    if(!s.ready||request.check()!=AxisSeamLink.Check.READY){
                        // An opened surface must not swallow the player before the real destination is ready.
                        var n=hit.face().n;
                        var edge=hit.position().add(n.mul(.04));
                        p.teleportTo(edge.x(),edge.y()-p.getEyeHeight(),edge.z());
                        var v=p.getDeltaMovement();
                        var normal=new net.minecraft.world.phys.Vec3(n.x(),n.y(),n.z());
                        p.setDeltaMovement(v.subtract(normal.scale(Math.min(0,v.dot(normal)))));
                        s.previous=p.getEyePosition();
                    }else{
                        var motion=p.getDeltaMovement();
                        if(PortalCommitQa.changeFace(p,s.scene,new DimensionTransition(target,request.target().position(),motion,p.getYRot(),p.getXRot(),
                            DimensionTransition.DO_NOTHING))!=null&&p.serverLevel()==target){
                            s.lastCross=elapsed;s.previous=null;s.resetScene();
                            publishView(s,p,!onNether,true);
                            LOG.info("X0_FACE_CROSS face={} next={} pos={} flying={}",hit.face(),target.dimension().location(),p.position(),p.getAbilities().flying);
                            return;
                        }
                    }
                }
            }
        }
        if(PHYSICAL && !SIX_FACES && elapsed-s.lastCross>7 && p.getZ()>-68 && p.getZ()<50 &&
             Math.abs(p.getX()-s.seamX)<10 && (onNether?p.getX()<s.seamX-0.14:p.getX()>s.seamX+0.14)) {
            // Identity X/Z grid and an integer vertical offset. Crossing never
            // tunnels through a destination block or snaps to a second lattice.
            var request=s.link.prepare(server,p);
            if(request.check()!=AxisSeamLink.Check.READY||REQUIRE_CLIENT_READY&&!s.ready) {
                double stopped=s.seamX+(onNether?0.14:-0.14);
                p.teleportTo(stopped,p.getY(),p.getZ());
                p.setDeltaMovement(0,p.getDeltaMovement().y,p.getDeltaMovement().z);
                if(elapsed%20==1) LOG.info("X0_REAL_CROSS blocked dimension={} reason={} source={}",
                    target.dimension().location(),REQUIRE_CLIENT_READY&&!s.ready?"CLIENT_NOT_READY":request.check(),p.position());
            }else {
                var out=request.target().position();
                var cell=BlockPos.containing(out);
                var motion=p.getDeltaMovement();
                var from=p.serverLevel();
                if(p.changeDimension(new DimensionTransition(target,out,motion,p.getYRot(),p.getXRot(),DimensionTransition.DO_NOTHING))!=null &&
                   p.serverLevel()==target){
                    s.lastCross=elapsed;
                    s.scene=UUID.randomUUID();
                    s.pieces=0;
                    s.ready=false;
                    LOG.info("X0_REAL_CROSS {} -> {} pos={} realGrid={} velocity={} vanillaTransition=true",from.dimension().location(),target.dimension().location(),out,cell,motion);
                    return;
                }
            }
        }
        if(elapsed%20==1||elapsed-s.lastCross==1||elapsed==s.changedAt){
            publishView(s,p,onNether,true);
            PortalCloudAtmosphereQa.send(target,p,s.scene);
        }
        if(elapsed%100==1)
            LOG.info("X0_AXIS_FLIGHT ageTicks={} dimension={} x={} y={} z={} flying={}",elapsed,p.serverLevel().dimension().location(),p.getX(),p.getY(),p.getZ(),p.getAbilities().flying);
        if(s.pieces>=WIDTH*WIDTH)return;
        int x=FIRST+(s.seamX>>4)+s.pieces%WIDTH,z=FIRST+s.pieces/WIDTH;
        var chunk=target.getChunkSource().getChunkNow(x,z);
        if(chunk==null)return;
        var dimensionType=target.dimensionTypeRegistration().unwrapKey();
        if(dimensionType.isEmpty())return;
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),target.registryAccess());
        try{
            var data=new ClientboundLevelChunkWithLightPacket(chunk,target.getChunkSource().getLightEngine(),null,null);
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buf,data);
            if(buf.readableBytes()>ScenePackets.MAX_BYTES)return;
            PacketDistributor.sendToPlayer(p,new ScenePackets.Piece(s.scene,target.dimension().location(),dimensionType.get().location(),
                BiomeManager.obfuscateSeed(target.getSeed()),false,HeavenReturnWindow.encodeHeight(arriveAnchor,WIDTH),
                x,z,ByteBufUtil.getBytes(buf)));
            s.pieces++;
        }finally{buf.release();}
    }

    private static void publishView(Run s,ServerPlayer p,boolean nether,boolean open){
        PacketDistributor.sendToPlayer(p,new View(s.scene,s.control,nether?TARGET_Y:s.floor,nether?s.floor:TARGET_Y,
            s.seamX,open,SIX_FACES?s.faces.mask(nether):-1));
    }

    private static boolean planeChunksReady(ServerLevel level,int x,int z){
        int cx=x>>4,cz=z>>4;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)
            if(level.getChunkSource().getChunkNow(cx+dx,cz+dz)==null)return false;
        return true;
    }

    private static boolean ownsGridBlock(ServerPlayer p,BlockPos at){
        return SIX_FACES||run.link.grid().ownsBlock(p.serverLevel()==run.origin,at.getX());
    }
    @SubscribeEvent public static void placed(BlockEvent.EntityPlaceEvent event){
        if(PHYSICAL&&!event.isCanceled()&&event.getEntity() instanceof ServerPlayer p&&run!=null&&run.player.equals(p.getUUID())){
            if(!ownsGridBlock(p,event.getPos())){
                event.setCanceled(true);
                LOG.info("X0_REAL_BLOCK denied hidden place dimension={} pos={}",p.serverLevel().dimension().location(),event.getPos());
                return;
            }
            LOG.info("X0_REAL_BLOCK place dimension={} pos={} block={}",p.serverLevel().dimension().location(),event.getPos(),event.getPlacedBlock());
        }
    }
    @SubscribeEvent public static void broken(BlockEvent.BreakEvent event){
        if(PHYSICAL&&!event.isCanceled()&&event.getPlayer() instanceof ServerPlayer p&&run!=null&&run.player.equals(p.getUUID())){
            if(!ownsGridBlock(p,event.getPos())){
                event.setCanceled(true);
                LOG.info("X0_REAL_BLOCK denied hidden break dimension={} pos={}",p.serverLevel().dimension().location(),event.getPos());
                return;
            }
            LOG.info("X0_REAL_BLOCK break dimension={} pos={} block={}",p.serverLevel().dimension().location(),event.getPos(),event.getState());
        }
    }
    static void clearClient(){client=null;}
    private SplitAxisFlightQa(){}
}

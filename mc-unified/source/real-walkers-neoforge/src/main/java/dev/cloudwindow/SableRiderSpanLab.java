package dev.cloudwindow;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

/** Opt-in, disposable save only: measures native contact at a geometric seam; never transports the player. */
@EventBusSubscriber(modid="realwalkers")
public final class SableRiderSpanLab {
    static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("sable_rider_span_qa");
    static ServerSubLevel craft;
    static ServerLevel other;
    static net.minecraft.server.level.ServerPlayer rider;
    static BlockPos deck;
    static final List<BlockPos> supports=new ArrayList<>();
    static int onDeck,groundedInSpan,independentWalkTicks;
    static boolean setup,released;
    static Vector3d previousLocal,observedLocal;
    static SableNativeDeck.Evidence observedEvidence=SableNativeDeck.Evidence.UNRELATED;
    static double observedVerticalVelocity;
    static boolean observedGround;
    static double minDeckX=Double.POSITIVE_INFINITY,maxDeckX=Double.NEGATIVE_INFINITY;
    static int expires,sharedFrames,start;
    static List<BlockPos> blocks=List.of();
    static boolean before;
    static long apertureEpoch;
    static int seamVetoTicks,postStart,postDeck;
    static boolean attemptHandoff;
    private static final boolean EXTRA_SHADER_BUDGET=Boolean.getBoolean("nativecloud.sableShaderFlightBudgetQa");
    static final boolean SHOWCASE=Boolean.getBoolean("nativecloud.sableLargeShowcase");
    static final boolean PARK_QA=SHOWCASE&&Boolean.getBoolean("nativecloud.sableSeamParkQa");
    static final boolean ROUND_TRIP=SHOWCASE&&!PARK_QA&&Boolean.getBoolean("nativecloud.sableOccupiedRoundTripQa");
    private static final long ROUND_TRIP_NS=600_000_000_000L;
    private static long roundTripStarted;
    private static int downLegs,upLegs;
    private static final ScenicFlightProfile scenic=new ScenicFlightProfile();
    private static boolean finishAfterContact;
    private static int contactGap,maxContactGap;
    private static double lastFlightClearance=Double.NaN;
    private static ShipPortalSpan.Aperture flightGate(){
        if(!ROUND_TRIP||craft==null||craft.getLevel().dimension().equals(angelgate.Gate.HEAVEN))return FLOOR;
        return ShipPortalSpan.reverse(FLOOR);
    }
    private static double flightDeltaY(){return flightGate().targetOffset().y();}
    private static int parkPhase, stationarySpanTicks, stationaryDeckTicks;
    private static boolean reachedSourceAfterRetreat;
    private static BlockPos parkLocalMin,parkLocalMax;
    private static final int PARK_DURATION_TICKS=600;
    static long lastShowcaseNativeTouch;
    static final int TRANSFER_Y=SHOWCASE?angelgate.Gate.ALTITUDE-angelgate.Gate.HEAVEN_FLOOR:192;
    static final ShipPortalSpan.Aperture FLOOR=new ShipPortalSpan.Aperture(ShipPortalSpan.Axis.Y,SHOWCASE?angelgate.Gate.HEAVEN_FLOOR+.125:127.5,-1,
        new ShipPortalSpan.V(0,TRANSFER_Y,0));
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        if(!Boolean.getBoolean("nativecloud.sableRiderSpanQa"))return;
        e.getDispatcher().register(Commands.literal("sablerspanlab").requires(c->c.hasPermission(2)).executes(c->{
            if(craft!=null)return 0;
            try{
                var server=c.getSource().getServer();
                var level=Objects.requireNonNull(server.getLevel(angelgate.Gate.HEAVEN));
                other=server.overworld();
                int glass=0;
                if(!SHOWCASE)for(int y=124;y<=127;y++)for(int x=19;x<=25;x++)for(int z=19;z<=25;z++){
                    var p=new BlockPos(x,y,z);var state=level.getBlockState(p);
                    if(state.isAir())continue;
                    var name=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
                    if(!name.getNamespace().equals("angel_cloud_gate")&&!name.getPath().contains("glass"))
                        throw new IllegalStateException("unexpected block in fixture aperture: "+name);
                    level.setBlockAndUpdate(p,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());glass++;
                }
                LOG.info("SABLE_RIDER_SPAN_FIXTURE removed {} sky-glass tiles inside the test aperture depth 124-127",glass);
                rider=c.getSource().getPlayerOrException();
                var anchor=SHOWCASE?new BlockPos(0,132,0):new BlockPos(22,132,22);
                for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
                    var p=anchor.offset(SHOWCASE?x*8:x,SHOWCASE?-2:-1,SHOWCASE?z*6:z);
                    if(!level.getBlockState(p).isAir())throw new IllegalStateException("dock occupied "+p);
                    supports.add(p);
                    level.setBlockAndUpdate(p,net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
                }
                craft=SHOWCASE?buildShowcaseHull(level,anchor):SablePlotLab.craft(level,anchor,false);
                start=server.getTickCount();
                apertureEpoch=start;
                attemptHandoff=Boolean.getBoolean("nativecloud.sableOccupiedTransferQa");
                if(ROUND_TRIP&&(!attemptHandoff||!SableOccupiedScenePrewarm.ENABLED))
                    throw new IllegalStateException("round-trip needs occupied transfer and destination scene prewarm");
                roundTripStarted=0;downLegs=upLegs=0;finishAfterContact=false;contactGap=maxContactGap=0;lastFlightClearance=Double.NaN;scenic.startApproach();
                var b=craft.getPlot().getBoundingBox();var local=new ArrayList<BlockPos>();
                for(int x=b.minX();x<=b.maxX();x++)for(int y=b.minY();y<=b.maxY();y++)for(int z=b.minZ();z<=b.maxZ();z++){
                    var p=new BlockPos(x,y,z);if(!level.getBlockState(p).isAir())local.add(p);
                }
                blocks=List.copyOf(local);
                if(PARK_QA){
                    var xs=local.stream().mapToInt(BlockPos::getX).summaryStatistics();
                    var ys=local.stream().mapToInt(BlockPos::getY).summaryStatistics();
                    var zs=local.stream().mapToInt(BlockPos::getZ).summaryStatistics();
                    parkLocalMin=new BlockPos(xs.getMin(),ys.getMin(),zs.getMin());
                    parkLocalMax=new BlockPos(xs.getMax()+1,ys.getMax()+1,zs.getMax()+1);
                    LOG.info("SABLE_PARK_ACTUAL_HULL_BOUNDS min={} max={}",parkLocalMin,parkLocalMax);
                }
                if((!SHOWCASE&&blocks.size()!=9)||(SHOWCASE&&blocks.size()<520))throw new IllegalStateException("deck size mismatch");
                deck=new BlockPos((b.minX()+b.maxX())/2,SHOWCASE?b.minY()+1:b.maxY(),(b.minZ()+b.maxZ())/2);
                if(SHOWCASE){
                    // Real boarding only. All captures use normal grounded survival input.
                    rider.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    rider.getAbilities().flying=false;
                    rider.onUpdateAbilities();
                    setup=true;
                }
                if(ROUND_TRIP)dev.realwalkers.DeckCombatQa.start(craft,blocks);
                if(attemptHandoff)SableOccupiedScenePrewarm.begin(rider,other,anchor.getX(),anchor.getZ());
                expires=server.getTickCount()+(ROUND_TRIP?2400:PARK_QA?2200:SHOWCASE?(EXTRA_SHADER_BUDGET?900:480):SableOccupiedScenePrewarm.ENABLED?240:140);
                LOG.info("SABLE_RIDER_SPAN_BEGIN original ship governed by native physics, hullBlocks={}, sourcePlaneY={}, targetPlaneY={}, deltaY={}",
                    blocks.size(),FLOOR.sourcePlane(),FLOOR.targetPlane(),TRANSFER_Y);
                LOG.info("SABLE_QA_FIXTURE_ID hull={}",craft.getUniqueId());
                return 1;
            }catch(RuntimeException x){expires=0;SableOccupiedScenePrewarm.discard(rider);LOG.error("SABLE_RIDER_SPAN_FAIL",x);return 0;}
        }));
    }
    public static void traceNativeMove(net.minecraft.server.level.ServerPlayer player,
                                       net.minecraft.network.protocol.game.ServerboundMovePlayerPacket packet,boolean beforeSable){
        if(!Boolean.getBoolean("nativecloud.sableOccupiedPacketTrace")||postStart==0||player!=rider
            ||craft==null||player.serverLevel()!=craft.getLevel())return;
        var helper=dev.ryanhcode.sable.Sable.HELPER;
        var tracked=helper.getTrackingSubLevel(player);
        var plot=helper.getContaining(player.serverLevel(),packet.getX(player.getX()),packet.getZ(player.getZ()));
        LOG.info("SABLE_OCCUPIED_CLIENT_MOVE age={} phase={} packetCoords={} deckTracked={} onGround={}",
            player.server.getTickCount()-postStart,beforeSable?"incoming":"handled",
            plot==craft?"expected_plot":plot!=null?"other_plot":"world",tracked==craft,player.onGround());
    }
    public static boolean holdEarlyWorldMove(net.minecraft.server.level.ServerPlayer player,
            net.minecraft.network.protocol.game.ServerboundMovePlayerPacket packet){
        if(!Boolean.getBoolean("nativecloud.sableEarlyMoveFenceQa")||postStart==0||player!=rider||craft==null
            ||!player.server.isSameThread()||player.serverLevel()!=craft.getLevel()||!packet.hasPosition()
            ||player.isPassenger()||!player.isAlive())return false;
        int age=player.server.getTickCount()-postStart;
        if(age<0||age>5||!SableOccupiedCrossing.onActualDestinationDeck(player,craft))return false;
        var helper=dev.ryanhcode.sable.Sable.HELPER;
        double px=packet.getX(player.getX()),pz=packet.getZ(player.getZ());
        if(!Double.isFinite(px)||!Double.isFinite(pz)||helper.getContaining(player.serverLevel(),px,pz)!=null
            ||packet.getY(player.getY())>player.getY()+.24)return false;
        LOG.info("SABLE_OCCUPIED_MOVE_FENCE held early world packet age={} intactNativeDeck=true",age);
        return true;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(postStart!=0){
            var sample=SableNativeDeck.sample(rider,craft);
            if(sample.evidence()==SableNativeDeck.Evidence.FRESH_DECK)postDeck++;
            if(e.getServer().getTickCount()-postStart>=24){
                LOG.info("SABLE_OCCUPIED_POST destination={} nativeDeckTicks={}/24 stillAlive={}",
                    rider.serverLevel().dimension().location(),postDeck,rider.isAlive());
                postStart=0;
                if(ROUND_TRIP&&(postDeck!=24||!rider.isAlive())){
                    expires=0;SableOccupiedScenePrewarm.discard(rider);DeckSeamGateLease.discard(rider);
                    LOG.error("SABLE_ROUND_TRIP_FAIL native deck contact {}/24",postDeck);return;
                }
                // Even the last crossing must leave room beyond the plane; completion is
                // checked by the scenic controller, not immediately on the 24th contact tick.
            }
        }
        if(expires==0)return;
        if(e.getServer().getTickCount()>=expires){expires=0;SableOccupiedScenePrewarm.discard(rider);LOG.error("SABLE_RIDER_SPAN_FAIL no fully crossing hull sequence");return;}
        try{
            int age=e.getServer().getTickCount()-start;
            if(ROUND_TRIP)dev.realwalkers.DeckCombatQa.sample(craft);
            if(attemptHandoff)SableOccupiedScenePrewarm.pump(rider);
            if(age==6&&!SHOWCASE){
                var p=craft.logicalPose().transformPosition(new Vector3d(deck.getX()+.5,deck.getY()+1.09,deck.getZ()+.5));
                rider.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                rider.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                rider.fallDistance=0;rider.teleportTo(p.x,p.y,p.z);
                rider.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);rider.hurtMarked=true;
                setup=true;
            }
            boolean deckContact=false;
            boolean ownsWorld=setup&&rider.serverLevel()==craft.getLevel();
            boolean walking=false;
            if(ownsWorld){
                var sample=SableNativeDeck.sample(rider,craft);
                deckContact=sample.evidence()==SableNativeDeck.Evidence.FRESH_DECK;
                if(SHOWCASE&&age%10==0&&!released)LOG.info("SABLE_SHOWCASE_BOARDING age={} feet={} evidence={} ground={} flying={}",
                    age,rider.position(),sample.evidence(),rider.onGround(),rider.getAbilities().flying);
                var local=craft.logicalPose().transformPositionInverse(new Vector3d(rider.getX(),rider.getY(),rider.getZ()));
                observedLocal=local;
                observedEvidence=sample.evidence();
                observedVerticalVelocity=rider.getDeltaMovement().y;
                observedGround=rider.onGround();
                if(deckContact){
                    lastShowcaseNativeTouch=e.getServer().getTickCount();
                    DeckSeamGateLease.noteNativeContact(rider,craft.getUniqueId(),apertureEpoch,
                        new net.minecraft.world.phys.Vec3(local.x,local.y,local.z),SableRiderSpanLab::liveLeaseProbe);
                    onDeck++;minDeckX=Math.min(minDeckX,local.x);maxDeckX=Math.max(maxDeckX,local.x);
                    if(previousLocal!=null){
                        double step=Math.hypot(local.x-previousLocal.x,local.z-previousLocal.z);
                        walking=step>.02&&step<.25;
                    }
                    previousLocal=local;
                }else previousLocal=null;
                if(onDeck>=22&&!released&&(!attemptHandoff||SableOccupiedScenePrewarm.ready(rider))){
                    released=true;
                    if(ROUND_TRIP){roundTripStarted=System.nanoTime();expires=e.getServer().getTickCount()+3600;}
                    if(!ROUND_TRIP&&EXTRA_SHADER_BUDGET&&SHOWCASE&&!PARK_QA)expires=e.getServer().getTickCount()+520;
                    for(var p:supports)craft.getLevel().setBlockAndUpdate(p,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle.of(craft)
                        .addLinearAndAngularVelocity(new Vector3d(SHOWCASE?0:.6,0,0),new Vector3d(0,SHOWCASE?0:.055,0));
                    LOG.info("SABLE_RIDER_SPAN_RELEASE native contact observed for {} ticks",onDeck);
                }
            }
            if(ROUND_TRIP&&released){
                if(!rider.isAlive()||rider.serverLevel()!=craft.getLevel())throw new IllegalStateException("flight rider lost: alive="+rider.isAlive()+" world="+rider.serverLevel().dimension().location());
                if(deckContact){contactGap=0;rider.fallDistance=0;}
                else {contactGap++;maxContactGap=Math.max(maxContactGap,contactGap);}
                if(contactGap>40)throw new IllegalStateException("continuous native deck contact lost: gap="+contactGap+" feet="+rider.position()+" evidence="+observedEvidence);
                if(age%40==0)LOG.info("SABLE_FLIGHT_RIDER alive={} freshDeck={} gap={} maxGap={} feet={} local={} fallDistance={}",rider.isAlive(),deckContact,contactGap,maxContactGap,rider.position(),observedLocal,rider.fallDistance);
            }
            if(SHOWCASE&&released&&craft.getLevel()==rider.serverLevel()){
                double targetSpeed=PARK_QA?parkSpeed(craft,deckContact,age): -4;
                if(ROUND_TRIP){
                    var gate=flightGate();
                    var bounds=craft.boundingBox();
                    double clearance=ScenicFlightProfile.clearance(gate.sourcePlane(),gate.forward(),bounds.minY(),bounds.maxY());
                    var body=dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle.of(craft);
                    var phase=scenic.phase();
                    targetSpeed=scenic.tick(gate.forward(),clearance,body.getLinearVelocity().y(),
                        !finishAfterContact&&SableOccupiedScenePrewarm.ready(rider)&&deckContact);
                    lastFlightClearance=clearance;
                    if(phase!=scenic.phase()||age%100==0)
                        LOG.info("SABLE_SCENIC_FLIGHT phase={} clearance={} measuredVy={} requestedVy={} holdTicks={}",
                            scenic.phase(),clearance,body.getLinearVelocity().y(),targetSpeed,scenic.holdTicks());
                    if(finishAfterContact&&postStart==0&&scenic.holdTicks()>=ScenicFlightProfile.HOLD_TICKS&&deckContact){
                        controlShowcaseDescent(craft,0);
                        expires=0;SableOccupiedScenePrewarm.discard(rider);DeckSeamGateLease.discard(rider);
                        LOG.info("SABLE_ROUND_TRIP_PHYSICAL_COMPLETE hull={} down={} up={} seconds={} clearance={} combatHits={} maxNativeContactGap={} visualPass=false",
                            craft.getUniqueId(),downLegs,upLegs,(System.nanoTime()-roundTripStarted)/1_000_000_000L,clearance,dev.realwalkers.DeckCombatQa.hits(),maxContactGap);
                        return;
                    }
                }
                controlShowcaseDescent(craft,targetSpeed);
                if(age%(PARK_QA?100:30)==0){
                    var body=dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle.of(craft);
                    LOG.info("SABLE_SHOWCASE_DESCENT age={} center={} velocity={}",age,craft.logicalPose().position(),body.getLinearVelocity());
                    if(!ROUND_TRIP&&(age==120||age==180)) {
                        reportWitness(craft.getLevel(),age,0);
                        reportWitness(other,age,TRANSFER_Y);
                    }
                }
            }
            var state=spanNow();
            boolean one=SubLevelContainer.getContainer(craft.getLevel()).getSubLevel(state.owner())==craft
                &&SubLevelContainer.getContainer(other).getSubLevel(state.owner())==null;
            if(!one)throw new IllegalStateException("unexpected identity change in geometry probe");
            if(state.target().isEmpty())before=true;
            if(state.straddles()){
                sharedFrames++;
                if(deckContact)groundedInSpan++;
                if(walking)independentWalkTicks++;
                boolean veto=DeckSeamGateLease.veto(rider);
                if(veto)seamVetoTicks++;
                var center=observedLocal==null?null:new Vector3d(observedLocal).sub(deck.getX()+.5,deck.getY()+1,deck.getZ()+.5);
                if(!PARK_QA||sharedFrames%100==0)LOG.info("SABLE_RIDER_SPAN_CONTACT playerInSource={} freshDeck={} walked={} scopedVeto={} evidence={} onGround={} feetFromDeck={} verticalBlocksPerTick={}",
                    ownsWorld,deckContact,walking,veto,observedEvidence,observedGround,center,observedVerticalVelocity);
            }
            if(state.mayHandOff()){
                if(PARK_QA&&(parkPhase!=3||!reachedSourceAfterRetreat))
                    throw new IllegalStateException("hull crossed before two held stops and a physical retreat");
                expires=0;
                if(DeckSeamGateLease.veto(rider))throw new IllegalStateException("tail-clear unexpectedly vetoed");
                DeckSeamGateLease.discard(rider);
                if(!before||sharedFrames<2||!released)throw new IllegalStateException("no sustained native hull overlap");
                if(attemptHandoff){
                    double dy=flightDeltaY();
                    if(!SableOccupiedScenePrewarm.validArrival(rider,rider.position().add(0,dy,0)))
                        throw new IllegalStateException("occupied crossing has no acknowledged destination terrain for arrival");
                    var former=craft.getLevel();
                    var oldBounds=craft.getPlot().getBoundingBox();
                    int oldX=oldBounds.minX(),oldY=oldBounds.minY(),oldZ=oldBounds.minZ();
                    var move=SableOccupiedCrossing.commit(craft,other,rider,new net.minecraft.world.phys.Vec3(0,dy,0),state);
                    SableOccupiedScenePrewarm.discard(rider);
                    craft=move.destination();postStart=e.getServer().getTickCount();postDeck=0;
                    LOG.info("SABLE_OCCUPIED_TRANSFER target={} sameHullAndPlayer=true positionError={} velocityError={} hullLinearError={} hullAngularError={} resolvedGroundSettle={} seamlessClaim=false",
                        other.dimension().location(),move.positionError(),move.velocityError(),move.linearError(),move.angularError(),move.deckSettle());
                    if(ROUND_TRIP){
                        if(former.dimension().equals(angelgate.Gate.HEAVEN))downLegs++;else upLegs++;
                        // Sable may choose another plot slot. Refresh actual hull-local geometry
                        // rather than applying the old plot's coordinates to the new pose.
                        var nextBounds=craft.getPlot().getBoundingBox();
                        int dx=nextBounds.minX()-oldX,by=nextBounds.minY()-oldY,dz=nextBounds.minZ()-oldZ;
                        var movedBlocks=new ArrayList<BlockPos>();
                        for(var b:blocks){
                            var p=b.offset(dx,by,dz);
                            if(craft.getLevel().getBlockState(p).isAir())
                                throw new IllegalStateException("relocated hull cell missing "+p);
                            movedBlocks.add(p);
                        }
                        blocks=List.copyOf(movedBlocks);deck=deck.offset(dx,by,dz);
                        other=former;before=false;sharedFrames=groundedInSpan=seamVetoTicks=0;
                        previousLocal=null;apertureEpoch++;
                        scenic.afterCrossing(flightGate().forward(),dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle.of(craft).getLinearVelocity().y());
                        lastFlightClearance=Double.NaN;
                        expires=e.getServer().getTickCount()+3600;
                        finishAfterContact=System.nanoTime()-roundTripStarted>=ROUND_TRIP_NS&&downLegs>0&&upLegs>0;
                        if(!finishAfterContact)SableOccupiedScenePrewarm.begin(rider,other,rider.getBlockX(),rider.getBlockZ());
                        LOG.info("SABLE_ROUND_TRIP_LEG hull={} down={} up={} next={} elapsedNs={}",
                            craft.getUniqueId(),downLegs,upLegs,other.dimension().location(),System.nanoTime()-roundTripStarted);
                        return;
                    }
                }
                LOG.info("SABLE_RIDER_SPAN_RESULT liveCrossing=true sharedTicks={} freshDeck={} scopedVeto={} sameHull={} tailClear=true transferred={}",sharedFrames,groundedInSpan,seamVetoTicks,one,attemptHandoff);
            }
        }catch(RuntimeException x){expires=0;SableOccupiedScenePrewarm.discard(rider);DeckSeamGateLease.discard(rider);LOG.error("SABLE_RIDER_SPAN_FAIL",x);}
    }
    /** Diagnostic only. Samples loaded source and destination shaft collision shapes without changing physics. */
    private static void reportWitness(ServerLevel level,int age,int deltaY){
        var counts = new java.util.TreeMap<String,Integer>();
        var examples = new ArrayList<String>();
        int missing=0;
        for(int x=-13;x<=13;x++) for(int z=-19;z<=19;z++){
            var pos = new BlockPos.MutableBlockPos();
            if(!level.hasChunkAt(pos.set(x,128+deltaY,z))){missing++;continue;}
            for(int y=125;y<=131;y++){
                pos.set(x,y+deltaY,z);
                var state = level.getBlockState(pos);
                if(state.isAir() || state.getCollisionShape(level,pos).isEmpty()) continue;
                String key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock())+"@"+y;
                counts.merge(key,1,Integer::sum);
                if(examples.size()<10)examples.add(key+":"+pos.toShortString());
            }
        }
        LOG.info("SABLE_SHOWCASE_WITNESS age={} dimension={} unloadedColumns={} shaftColliders={} sample={}",
            age,level.dimension().location(),missing,counts,examples);
    }
    // Use velocity/torque through Sable, not pose overrides or scripted player movement.
    // Test-only throttle. Uses a bounded, native velocity correction, never a pose assignment.
    private static double parkSpeed(ServerSubLevel hull,boolean deckContact,int age){
        double low=Double.POSITIVE_INFINITY, high=Double.NEGATIVE_INFINITY;
        for(int x:new int[]{parkLocalMin.getX(),parkLocalMax.getX()})
            for(int y:new int[]{parkLocalMin.getY(),parkLocalMax.getY()})
                for(int z:new int[]{parkLocalMin.getZ(),parkLocalMax.getZ()}){
                    double by=hull.logicalPose().transformPosition(new Vector3d(x,y,z)).y;
                    low=Math.min(low,by);high=Math.max(high,by);
                }
        double midpoint=(low+high)*.5, boundary=FLOOR.sourcePlane();
        // Allow a clean retreat so both source and target portions demonstrably disappear/reappear.
        if(parkPhase==1){
            if(low<=boundary+.35)return 4;
            reachedSourceAfterRetreat=spanNow().target().isEmpty();
            if(!reachedSourceAfterRetreat)return 3;
            LOG.info("SABLE_PARK_RETREAT hull={} returnedFullyToSource=true",hull.getUniqueId());
            parkPhase=2;
        }
        if(parkPhase==3)return -4;
        var handle=dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle.of(hull);
        double speed=handle.getLinearVelocity().length();
        if(Math.abs(midpoint-boundary)<.6&&speed<.5&&spanNow().straddles()){
            stationarySpanTicks++;
            if(deckContact)stationaryDeckTicks++;
            if(stationarySpanTicks==1||stationarySpanTicks%100==0)
                LOG.info("SABLE_PARK_HOLD phase={} ticks={} deck={} speed={} hull={}",
                    parkPhase,stationarySpanTicks,stationaryDeckTicks,speed,hull.getUniqueId());
            if(stationarySpanTicks>=PARK_DURATION_TICKS){
                LOG.info("SABLE_PARK_HELD phase={} ticks={} deck={} hull={}",
                    parkPhase,stationarySpanTicks,stationaryDeckTicks,hull.getUniqueId());
                stationarySpanTicks=stationaryDeckTicks=0;
                parkPhase=parkPhase==0?1:3;
            }
        }else if(stationarySpanTicks!=0){
            stationarySpanTicks=stationaryDeckTicks=0;
        }
        // Correct the steady fall from gravity in the bounded physical controller.
        if(parkPhase==1)return 4;
        if(parkPhase==3)return -4;
        double requested=Math.clamp((boundary-midpoint)*2.4+1.1,-3,4);
        if(age%12==0&&stationarySpanTicks==0)
            LOG.info("SABLE_PARK_APPROACH phase={} low={} high={} center={} speed={} target={}",
                parkPhase,low,high,midpoint,handle.getLinearVelocity().y(),requested);
        return requested;
    }
    private static void controlShowcaseDescent(ServerSubLevel hull,double targetSpeed){
        var handle=dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle.of(hull);
        if(!handle.isValid())return;
        var v=handle.getLinearVelocity(); var omega=new Vector3d(handle.getAngularVelocity());
        var up=hull.logicalPose().orientation().transform(new Vector3d(0,1,0));
        var correction=up.cross(new Vector3d(0,1,0),new Vector3d()).mul(2.4);
        // Actual Actions measurements show stationary hull at requested +0.79 m/s.
        // Compensate native gravity in round-trip controller, not in geometric position.
        double corrected=ROUND_TRIP?ScenicFlightProfile.gravityCompensated(targetSpeed):targetSpeed;
        var dv=new Vector3d(-v.x()*.20,(PARK_QA||ROUND_TRIP)?Math.clamp((corrected-v.y())*.52,-.8,1.6):Math.clamp((targetSpeed-v.y())*.32,-.65,.65),-v.z()*.20);
        var dw=correction.sub(omega.mul(.58)).mul(.43);
        handle.addLinearAndAngularVelocity(dv,dw);
    }
    static boolean keepTestRiderWithHull(net.minecraft.world.entity.Entity entity) {
        if(!SHOWCASE||entity!=rider||craft==null||expires==0||!setup||!released||
           !rider.isAlive()||rider.isSpectator()||rider.serverLevel()!=craft.getLevel())return false;
        int tick=rider.server.getTickCount();
        if(tick<lastShowcaseNativeTouch||tick-lastShowcaseNativeTouch>4)return false;
        // Broad y=100 fallback must not bypass the active same-hull contract.
        // This only vetoes individual travel. It cannot move or attach the rider.
        var at=rider.position();
        var f=craft.logicalPose().transformPositionInverse(new Vector3d(at.x,at.y,at.z));
        var box=craft.getPlot().getBoundingBox();
        return f.x>=box.minX()-.32&&f.x<=box.maxX()+1.32&&
            f.z>=box.minZ()-.32&&f.z<=box.maxZ()+1.32&&
            f.y>=box.minY()-.85&&f.y<=box.maxY()+2.3;
    }
    private static DeckSeamGateLease.Probe liveLeaseProbe(net.minecraft.server.level.ServerPlayer p){
        if(craft==null||!released||expires==0||p.serverLevel()!=craft.getLevel())return null;
        if(!spanNow().straddles())return new DeckSeamGateLease.Probe(craft.getUniqueId(),apertureEpoch,false,false,null);
        var f=craft.logicalPose().transformPositionInverse(new Vector3d(p.getX(),p.getY(),p.getZ()));
        boolean inside=SHOWCASE?Math.abs(p.getX()-.5)<20&&Math.abs(p.getZ()-.5)<20&&Math.abs(p.getY()-flightGate().sourcePlane())<4:p.getX()>19&&p.getX()<26&&p.getZ()>19&&p.getZ()<26&&Math.abs(p.getY()-127.5)<3;
        return new DeckSeamGateLease.Probe(craft.getUniqueId(),apertureEpoch,true,inside,
            new net.minecraft.world.phys.Vec3(f.x,f.y,f.z));
    }
    private static ServerSubLevel buildShowcaseHull(ServerLevel level,BlockPos anchor){
        var cells=new java.util.LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        var b=net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState();
        var hull=net.minecraft.world.level.block.Blocks.DARK_OAK_PLANKS.defaultBlockState();
        var trim=net.minecraft.world.level.block.Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState();
        for(int z=-18;z<=18;z++){
            int w=Math.max(1,12-Math.max(0,Math.abs(z)-8));
            for(int x=-w;x<=w;x++){
                cells.put(anchor.offset(x,0,z),Math.abs(x)==w?trim:b);
                if(Math.abs(x)<=w-2)cells.put(anchor.offset(x,-1,z),hull);
                if(Math.abs(x)==w&&Math.abs(z)>2)cells.put(anchor.offset(x,1,z),trim);
                if(ROUND_TRIP&&(Math.abs(x)==w||Math.abs(z)==18)){
                    cells.put(anchor.offset(x,1,z),trim);
                    cells.put(anchor.offset(x,2,z),net.minecraft.world.level.block.Blocks.SPRUCE_FENCE.defaultBlockState());
                }
                if(z>=9&&z<=14&&Math.abs(x)<=3&&(Math.abs(x)==3||z==14)){
                    cells.put(anchor.offset(x,1,z),hull);
                    cells.put(anchor.offset(x,2,z),hull);
                    cells.put(anchor.offset(x,3,z),trim);
                }
            }
        }
        // The gangway is part of the real moving vessel: it remains attached on descent.
        for(int z=-1;z<=1;z++)cells.put(anchor.offset(13,0,z),trim);
        if(ROUND_TRIP)for(int z:new int[]{-1,1})cells.put(anchor.offset(13,1,z),net.minecraft.world.level.block.Blocks.SPRUCE_FENCE.defaultBlockState());
        for(int y=1;y<=6;y++)cells.put(anchor.offset(0,y,-9),trim);
        for(int x=-3;x<=3;x++)cells.put(anchor.offset(x,6,-9),trim);
        for(var pos:cells.keySet()){
            if(!level.hasChunkAt(pos)||!level.isEmptyBlock(pos))
                throw new IllegalStateException("large vessel assembly berth blocked or not loaded: "+pos);
        }
        cells.forEach((pos,state)->level.setBlockAndUpdate(pos,state));
        var points=new ArrayList<>(cells.keySet());
        LOG.info("SABLE_SHOWCASE_HULL width=26 length=37 blocks={} boarding=manual",points.size());
        return dev.ryanhcode.sable.api.SubLevelAssemblyHelper.assembleBlocks(level,anchor,points,
            dev.ryanhcode.sable.companion.math.BoundingBox3i.from(points));
    }
    private static ShipPortalSpan.Span spanNow(){
            var pose=craft.logicalPose();
            var parts=new ArrayList<ShipPortalSpan.Box>();
            for(var b:blocks){
                Vector3d low=new Vector3d(Double.POSITIVE_INFINITY),high=new Vector3d(Double.NEGATIVE_INFINITY);
                for(int x=0;x<2;x++)for(int y=0;y<2;y++)for(int z=0;z<2;z++){
                    var p=pose.transformPosition(new Vector3d(b.getX()+x,b.getY()+y,b.getZ()+z));
                    low.min(p);high.max(p);
                }
                parts.add(new ShipPortalSpan.Box(new ShipPortalSpan.V(low.x,low.y,low.z),new ShipPortalSpan.V(high.x,high.y,high.z)));
            }
            return ShipPortalSpan.split(craft.getUniqueId(),parts,flightGate());
    }
}

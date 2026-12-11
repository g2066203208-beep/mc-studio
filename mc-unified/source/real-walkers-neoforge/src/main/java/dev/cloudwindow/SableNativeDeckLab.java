package dev.cloudwindow;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3d;

import java.util.ArrayList;

@EventBusSubscriber(modid="realwalkers")
public final class SableNativeDeckLab {
    static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("native_deck_qa");
    static ServerSubLevel hull;
    static ServerPlayer rider;
    static int start,fresh,airAfterDeck,landedAgain,carried,worldMotionMatches;
    static Vector3d lastLocal,lastWorld;
    static double maxCarrierHorizontal,maxMatchingHorizontal;
    static double localMin=Double.POSITIVE_INFINITY,localMax=Double.NEGATIVE_INFINITY;
    static boolean setup,impulse;
    static BlockPos localCenter;
    static final ArrayList<BlockPos> dock=new ArrayList<>();
    static SableNativeDeck.Evidence last;
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        if(!Boolean.getBoolean("nativecloud.sableDeckQa"))return;
        e.getDispatcher().register(Commands.literal("sabledecklab").requires(c->c.hasPermission(2)).executes(c->{
            if(hull!=null)return 0;
            try{
                rider=c.getSource().getPlayerOrException();var world=rider.serverLevel();
                var root=new BlockPos(23,140,23);
                var points=new ArrayList<BlockPos>();
                for(int x=-4;x<=4;x++)for(int z=-3;z<=3;z++){
                    var p=root.offset(x,0,z);world.getChunkAt(p);
                    if(!world.getBlockState(p).isAir())throw new IllegalStateException("deck fixture is occupied");
                    points.add(p);
                    // Temporary QA dock: provide a floor directly below the physical ship, not below the player.
                    var support=p.below();
                    if(!world.getBlockState(support).isAir())throw new IllegalStateException("dock fixture is occupied");
                    world.setBlockAndUpdate(support,Blocks.SMOOTH_STONE.defaultBlockState());dock.add(support);
                }
                for(var p:points)world.setBlockAndUpdate(p,Blocks.OAK_PLANKS.defaultBlockState());
                hull=SubLevelAssemblyHelper.assembleBlocks(world,root,points,BoundingBox3i.from(points));
                var b=hull.getPlot().getBoundingBox();localCenter=new BlockPos((b.minX()+b.maxX())/2,b.maxY(),(b.minZ()+b.maxZ())/2);
                start=world.getServer().getTickCount();return 1;
            }catch(Throwable t){LOG.error("SABLE_RIDER_FAIL",t);return 0;}
        }));
    }
    @SubscribeEvent public static void player(PlayerTickEvent.Post e){
        if(rider==null||e.getEntity()!=rider||hull==null)return;
        int age=rider.server.getTickCount()-start;
        if(age==6&&!setup){
            var world=hull.logicalPose().transformPosition(new Vector3d(localCenter.getX()+.5,localCenter.getY()+1.09,localCenter.getZ()+.5));
            rider.setGameMode(GameType.SURVIVAL);
            rider.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);rider.fallDistance=0;
            rider.teleportTo(world.x,world.y,world.z);
            rider.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);rider.hurtMarked=true;
            LOG.info("SABLE_RIDER_FIXTURE worldSpot={} platformPose={} plotTop={}",world,hull.logicalPose().position(),localCenter.getY());
            setup=true;LOG.info("SABLE_RIDER_READY natural collision expected, did not set tracking");
        }
        if(!setup)return;
        if(age>220){
            LOG.info("SABLE_RIDER_RESULT freshDeckTicks={} airborneAfterContact={} landedAgainTicks={} inheritedVelocityTicks={} localTravel={} motionMatches={} maxCarrierHorizontal={} maxMatchingHorizontal={}",
                fresh,airAfterDeck,landedAgain,carried,localMax-localMin,worldMotionMatches,maxCarrierHorizontal,maxMatchingHorizontal);
            rider=null;return;
        }
        var o=SableNativeDeck.sample(rider,hull);
        var worldPos=new Vector3d(rider.getX(),rider.getY(),rider.getZ());
        var local=hull.logicalPose().transformPositionInverse(new Vector3d(worldPos));
        if(lastLocal!=null&&lastWorld!=null&&last==SableNativeDeck.Evidence.FRESH_DECK&&
           o.evidence()==SableNativeDeck.Evidence.FRESH_DECK){
            var projected=hull.logicalPose().transformPosition(new Vector3d(lastLocal));
            var expected=projected.sub(lastWorld,new Vector3d());
            var actual=worldPos.sub(lastWorld,new Vector3d());
            double speed=Math.hypot(expected.x,expected.z);
            maxCarrierHorizontal=Math.max(maxCarrierHorizontal,speed);
            double error=Math.hypot(expected.x-actual.x,expected.z-actual.z);
            if(speed>.006&&error<.008){
                worldMotionMatches++;
                maxMatchingHorizontal=Math.max(maxMatchingHorizontal,speed);
                if(worldMotionMatches==1)LOG.info("SABLE_RIDER_MATCH world-horizontal player={} hull={} error={}",actual,expected,error);
            }
        }
        lastLocal=local;lastWorld=worldPos;
        if(o.evidence()==SableNativeDeck.Evidence.FRESH_DECK){
            fresh++;localMin=Math.min(localMin,local.x);localMax=Math.max(localMax,local.x);
            if(airAfterDeck>0)landedAgain++;
            if(o.carriedBlocksPerTick().lengthSqr()>1e-5)carried++;
            if(fresh==20&&!impulse){
                impulse=true;
                // Real physics impulse only after actual Native contact; does not set Entity movement or tracking.
                for(var block:dock)if(hull.getLevel().getBlockState(block).is(Blocks.SMOOTH_STONE))
                    hull.getLevel().setBlockAndUpdate(block,Blocks.AIR.defaultBlockState());
                RigidBodyHandle.of(hull).addLinearAndAngularVelocity(new Vector3d(.9,4,0),new Vector3d(0,.06,0));
                LOG.info("SABLE_RIDER_NATURAL contact established; applied small hull motion");
            }
        }else if(fresh>0&&!rider.onGround()&&o.evidence()==SableNativeDeck.Evidence.STALE_OR_AIRBORNE){airAfterDeck++;}
        if(o.evidence()!=last||age%20==0){
            LOG.info("SABLE_RIDER_EVIDENCE {} ground={} local=({},{},{}) own={} carried={}",
                o.evidence(),rider.onGround(),local.x,local.y,local.z,o.ownBlocksPerTick(),o.carriedBlocksPerTick());
        }
        last=o.evidence();
    }
}

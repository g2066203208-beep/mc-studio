package dev.realwalkers;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.drill.DrillBlockEntity;
import com.mojang.logging.LogUtils;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** QA fixture only: compile into a temporary jar; never distribute. */
@EventBusSubscriber(modid="realwalkers")
public final class RobotDrillHorizontalQA {
    private static final String SAVE="RobotHorizontalQA";
    private static final BlockPos STONE=new BlockPos(193,245,193), CONTROL=STONE.above();
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static int tick;
    private static boolean inactive, baseline;
    private static ServerLevel drive, world;
    private static BlockPos actuator, shaft;
    private static net.minecraft.world.level.block.state.BlockState part(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create",name)).defaultBlockState();
    }
    private static float speed(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof KineticBlockEntity node? node.getSpeed():Float.NaN;
    }
    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!Boolean.getBoolean("realwalkers.robot.drillHorizontalQA")
            || !(event.getEntity() instanceof ServerPlayer p)
            || !p.server.isSingleplayer() || !SAVE.equals(p.server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize().getFileName().toString()) || inactive) return;
        try {
            if (++tick==75) {
                drive=p.server.getLevel(RobotWorkshop.LEVEL); world=p.server.overworld();
                if (drive==null) throw new IllegalStateException("No workshop dimension");
                var origin=RobotWorkshop.assemblyOrigin(p);
                int di=20, si=12, mi=8;
                var slots=RobotAssembly.CELLS;
                var d=slots[di].world(origin);
                shaft=slots[si].world(origin);
                actuator=slots[mi].world(origin);
                if (!d.west().equals(shaft) || !shaft.west().equals(actuator)) throw new IllegalStateException("Not three adjacent body slots");
                var drill=part("mechanical_drill").setValue(BlockStateProperties.FACING,Direction.EAST);
                var axis=part("shaft").setValue(BlockStateProperties.AXIS,Direction.Axis.X);
                drive.setBlockAndUpdate(d,drill); drive.setBlockAndUpdate(shaft,axis);
                drive.setBlockAndUpdate(actuator,Blocks.AIR.defaultBlockState());
                for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++)
                    world.setBlockAndUpdate(STONE.offset(dx,-1,dz),Blocks.BEDROCK.defaultBlockState());
                world.setBlockAndUpdate(STONE,Blocks.STONE.defaultBlockState());
                world.setBlockAndUpdate(CONTROL,Blocks.STONE.defaultBlockState());
                p.setGameMode(GameType.SURVIVAL);
                p.teleportTo(world,192.44,245,193.5,Set.of(),0,0);
                p.addTag(RobotBody.TAG);
                int[] model=new int[slots.length];
                model[di]=Block.getId(drill); model[si]=Block.getId(axis);
                RobotBody.apply(p,model);
                LOG.info("DRILL_EAST_QA setup drill={} shaft={} motor={} target={} control={}",d,shaft,actuator,STONE,CONTROL);
            }
            if (tick==130) {
                baseline=world.getBlockState(STONE).is(Blocks.STONE)
                    && speed(drive,shaft.east())==0f;
                LOG.info("DRILL_EAST_QA unpowered_target_intact={} shaftRPM={}",baseline,speed(drive,shaft));
                var motor=part("creative_motor").setValue(BlockStateProperties.FACING,Direction.EAST);
                drive.setBlockAndUpdate(actuator,motor);
                var model=RobotBody.shape(p).states().clone();
                model[8]=Block.getId(motor);
                RobotBody.apply(p,model);
            }
            if (tick==155 || tick==240 || tick==340) {
                float rpm=speed(drive,shaft.east()), shaftRPM=speed(drive,shaft), motorRPM=speed(drive,actuator);
                boolean active=drive.getBlockEntity(shaft.east()) instanceof DrillBlockEntity drill && rpm!=0 && Float.isFinite(rpm) && !drill.isOverStressed();
                boolean intact=world.getBlockState(CONTROL).is(Blocks.STONE), broken=world.getBlockState(STONE).isAir();
                LOG.info("DRILL_EAST_QA tick={} motorRPM={} shaftRPM={} drillRPM={} targetBroken={} controlIntact={} pos={} yaw={}",
                    tick,motorRPM,shaftRPM,rpm,broken,intact,p.position(),p.yBodyRot);
                if(tick==340) {
                    LOG.info("DRILL_EAST_QA FINAL passed={}", baseline && active && shaftRPM!=0 && Float.isFinite(shaftRPM) && motorRPM!=0 && Float.isFinite(motorRPM) && broken && intact);
                    inactive=true;
                }
            }
        } catch (Throwable failure) {
            inactive=true;
            LOG.error("DRILL_EAST_QA FAILURE",failure);
        }
    }
}

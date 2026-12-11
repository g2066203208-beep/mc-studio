package dev.cloudwindow;

import angelgate.Gate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.LoggerFactory;
import java.nio.file.Files;
import java.nio.file.Path;

/** Source-only integrated-server fixture. All setup precedes measured native ship flight. */
@EventBusSubscriber(modid="realwalkers")
public final class HeavenCaptureDriverQa {
    private static final String FLAG=System.getProperty("nativecloud.heavenCaptureReady","");
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("heaven_capture_driver");
    private static int phase,started;
    private static ServerPlayer player;
    private static void cmd(String command)throws Exception {
        var source=player.createCommandSourceStack().withPermission(4);
        int result=player.server.getCommands().getDispatcher().execute(command,source);
        LOG.info("HEAVEN_CAPTURE_COMMAND result={} command={}",result,command);
    }
    private static boolean loaded(ServerLevel level,int half){
        for(int x=-half;x<half;x++)for(int z=-half;z<half;z++)
            if(level.getChunkSource().getChunkNow(x,z)==null)return false;
        return true;
    }
    private static void clear(ServerLevel level,int x0,int x1,int y0,int y1,int z0,int z1){
        var cursor=new BlockPos.MutableBlockPos();
        for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++){
            cursor.set(x,y,z);
            if(!level.isEmptyBlock(cursor))level.setBlock(cursor,Blocks.AIR.defaultBlockState(),3);
        }
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        if(FLAG.isEmpty()||phase>=4)return;
        var server=event.getServer();
        if(!server.isSingleplayer()||!server.getWorldData().getLevelName().equals("SourceHeavenStressQA"))return;
        if(phase==0){
            if(!Files.isRegularFile(Path.of(FLAG))||server.getPlayerList().getPlayers().size()!=1)return;
            player=server.getPlayerList().getPlayers().getFirst();
            started=server.getTickCount();
        }
        if(server.getTickCount()-started>2400){
            LOG.error("HEAVEN_CAPTURE_FAIL phase={} timed out",phase);phase=4;return;
        }
        try{
            var heaven=server.getLevel(Gate.HEAVEN);
            var overworld=server.overworld();
            if(heaven==null)throw new IllegalStateException("Heaven dimension unavailable");
            if(phase==0){
                cmd("execute in minecraft:overworld run forceload add -64 -64 63 63");
                cmd("execute in angel_cloud_gate:heaven run forceload add -48 -48 47 47");
                cmd("execute in minecraft:overworld run time set noon");
                cmd("gamerule doDaylightCycle false");
                cmd("execute in angel_cloud_gate:heaven run time set noon");
                phase=1;LOG.info("HEAVEN_CAPTURE_WAIT_CHUNKS");
            }else if(phase==1){
                if(!loaded(overworld,4)||!loaded(heaven,3))return;
                cmd("angelgate setup");
                clear(heaven,-20,20,96,140,-20,20);
                clear(overworld,-14,14,Gate.ALTITUDE-45,Gate.ALTITUDE+2,-19,19);
                var pane=new BlockPos(0,Gate.HEAVEN_FLOOR,0);
                var pair=new BlockPos(0,Gate.ALTITUDE,0);
                heaven.setBlockAndUpdate(pane,Gate.PANE.get().defaultBlockState());
                overworld.setBlockAndUpdate(pair,Gate.PANE.get().defaultBlockState());
                heaven.setBlockAndUpdate(new BlockPos(1,126,0),Blocks.SMOOTH_STONE.defaultBlockState());
                cmd("execute in angel_cloud_gate:heaven run tp @s 1.48 127.4 0.5 90 62");
                player.setGameMode(GameType.SURVIVAL);
                player.getAbilities().flying=false;player.onUpdateAbilities();
                phase=2;started=server.getTickCount();
                LOG.info("HEAVEN_CAPTURE_PLAYER_AT_GATE {}",player.position());
            }else if(phase==2&&server.getTickCount()-started>=20){
                var marker=Path.of(FLAG+".client-dimension");
                if(!Files.isRegularFile(marker)||!Files.readString(marker).equals(Gate.HEAVEN.location().toString()))return;
                LOG.info("HEAVEN_CAPTURE_CLIENT_SYNC confirmed Heaven render world before opening and staging");
                if(player.serverLevel()!=heaven)throw new IllegalStateException("setup player not in Heaven");
                var pane=new BlockPos(0,Gate.HEAVEN_FLOOR,0);
                if(!player.gameMode.destroyBlock(pane)||!heaven.isEmptyBlock(pane)||!overworld.isEmptyBlock(new BlockPos(0,Gate.ALTITUDE,0)))
                    throw new IllegalStateException("native survival break did not open paired gate");
                heaven.setBlockAndUpdate(new BlockPos(1,126,0),Blocks.AIR.defaultBlockState());
                for(int x=15;x<=19;x++)for(int z=-2;z<=2;z++)
                    heaven.setBlockAndUpdate(new BlockPos(x,132,z),Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                cmd("tp @s 17.5 133 0.5 90 16");
                cmd("sablerspanlab");
                if(SableRiderSpanLab.craft==null||SableRiderSpanLab.expires==0)
                    throw new IllegalStateException("native ship/crew assembly failed");
                phase=3;started=server.getTickCount();
                LOG.info("HEAVEN_CAPTURE_HULL_ASSEMBLED");
            }else if(phase==3&&server.getTickCount()-started>=12){
                // One explicit pre-flight placement; no teleportation during flight.
                cmd("tp @s 9.5 133.15 0.5 90 16");
                player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                player.fallDistance=0;
                phase=4;
                LOG.info("HEAVEN_CAPTURE_BOARDING initial placement; subsequent contact and motion are native");
            }
        }catch(Exception|LinkageError ex){
            phase=4;LOG.error("HEAVEN_CAPTURE_FAIL setup",ex);
        }
    }
    private HeavenCaptureDriverQa(){}
}

package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Sample the existing Qicheng generator, without generating, loading or changing terrain. */
@EventBusSubscriber(modid="aeroprobe")
public final class QichengTradeCorridorSurvey {
    private static final int X0=-10176,X1=-4224,Z0=12032,Z1=13184,STEP=64;
    private static final int NX=(X1-X0)/STEP+1,TOTAL=NX*((Z1-Z0)/STEP+1);
    private static final Path ARM=Path.of(".qicheng-trade-survey"), PART=Path.of("evidence/qicheng-trade-survey.partial.csv"),
        OUT=Path.of("evidence/qicheng-trade-survey.csv");
    private static int next;
    private static boolean started,done;
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if(done||!Boolean.getBoolean("realwalkers.qichengTradeSurvey")||!Files.isRegularFile(ARM))return;
        var server=event.getServer();var w=server.overworld();
        if(server.isDedicatedServer()||server.getPlayerCount()!=1||server.getTickCount()<100||
           w.getSeed()!=162601||w.getHeight()<1000||!"Qicheng".equals(server.getWorldData().getLevelName())||
           !(w.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator g))return;
        try {
            if(!started){
                if(Files.exists(OUT)||Files.exists(PART)){done=true;return;}
                Files.writeString(PART,"x,z,solidFloorY,worldSurfaceY,biome\n",StandardOpenOption.CREATE_NEW);
                started=true;
            }
            if(server.getCurrentSmoothedTickTime()>105)return;
            var height=LevelHeightAccessor.create(w.getMinBuildHeight(),w.getHeight());
            var random=w.getChunkSource().randomState();
            var data=new StringBuilder();
            long until=System.nanoTime()+10_000_000L;
            for(int i=0;i<12&&next<TOTAL&&(i==0||System.nanoTime()<until);i++){
                int x=X1-STEP*(next%NX),z=Z0+STEP*(next/NX);
                int floor=g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,height,random)-1;
                int surface=g.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,height,random)-1;
                var biome=g.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock(floor),QuartPos.fromBlock(z),random.sampler());
                data.append(x).append(',').append(z).append(',').append(floor).append(',').append(surface).append(',')
                    .append(biome.unwrapKey().map(k->k.location().toString()).orElse("unknown")).append('\n');
                next++;
            }
            if(!data.isEmpty())Files.writeString(PART,data,StandardOpenOption.APPEND);
            if(next==TOTAL){
                Files.move(PART,OUT,StandardCopyOption.ATOMIC_MOVE);
                done=true;
                LogUtils.getLogger().info("QICHENG_TRADE_SURVEY complete: {} columns, no chunk tickets or edits",next);
            }
        }catch(Exception e){done=true;LogUtils.getLogger().error("QICHENG_TRADE_SURVEY stopped after {} samples",next,e);}
    }
}

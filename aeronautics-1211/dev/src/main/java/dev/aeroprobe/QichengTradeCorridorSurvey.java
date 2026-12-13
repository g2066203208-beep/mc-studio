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
    private static final int NX=(X1-X0)/STEP+1,COARSE_TOTAL=NX*((Z1-Z0)/STEP+1);
    private static final boolean DETOURS=Boolean.getBoolean("realwalkers.qichengTradeProbeDetours");
    private static final boolean TERMINALS=Boolean.getBoolean("realwalkers.qichengTradeProbeTerminals");
    private static final boolean FINE=TERMINALS||DETOURS||Boolean.getBoolean("realwalkers.qichengTradeSurveyFine");
    private static final Path REQUEST=Path.of(TERMINALS?"planning/intercity-terminal-native-probe.csv":DETOURS?"planning/cart-grade-detour-native-probe.csv":"planning/qicheng-trade-fine-points.csv");
    private static java.util.List<int[]> points;
    private static int total=COARSE_TOTAL;
    private static final Path ARM=Path.of(".qicheng-trade-survey"), PART=Path.of(TERMINALS?"evidence/intercity-terminals.partial.csv":DETOURS?"evidence/qicheng-cart-detours.partial.csv":FINE?"evidence/qicheng-trade-fine.partial.csv":"evidence/qicheng-trade-survey.partial.csv"),
        OUT=Path.of(TERMINALS?"evidence/intercity-terminals.csv":DETOURS?"evidence/qicheng-cart-detours.csv":FINE?"evidence/qicheng-trade-fine.csv":"evidence/qicheng-trade-survey.csv");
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
                if(FINE){
                    var lines=Files.readAllLines(REQUEST);
                    if(lines.isEmpty()||lines.size()>4600)throw new IllegalArgumentException("invalid fine sample count");
                    points=new java.util.ArrayList<>();
                    for(var line:lines){
                        var v=line.split(",");
                        if(v.length!=2)throw new IllegalArgumentException("invalid sample row");
                        int x=Integer.parseInt(v[0]), z=Integer.parseInt(v[1]);
                        if(x<-10500||x>-4000||z<11500||z>13800)throw new IllegalArgumentException("sample outside agreed corridor");
                        points.add(new int[]{x,z});
                    }
                    total=points.size();
                }
                Files.writeString(PART,"x,z,solidFloorY,worldSurfaceY,biome\n",StandardOpenOption.CREATE_NEW);
                started=true;
            }
            if(server.getCurrentSmoothedTickTime()>105)return;
            var height=LevelHeightAccessor.create(w.getMinBuildHeight(),w.getHeight());
            var random=w.getChunkSource().randomState();
            var data=new StringBuilder();
            long until=System.nanoTime()+10_000_000L;
            for(int i=0;i<12&&next<total&&(i==0||System.nanoTime()<until);i++){
                int x=FINE?points.get(next)[0]:X1-STEP*(next%NX),z=FINE?points.get(next)[1]:Z0+STEP*(next/NX);
                int floor=g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,height,random)-1;
                int surface=g.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,height,random)-1;
                var biome=g.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock(floor),QuartPos.fromBlock(z),random.sampler());
                data.append(x).append(',').append(z).append(',').append(floor).append(',').append(surface).append(',')
                    .append(biome.unwrapKey().map(k->k.location().toString()).orElse("unknown")).append('\n');
                next++;
            }
            if(!data.isEmpty())Files.writeString(PART,data,StandardOpenOption.APPEND);
            if(next==total){
                Files.move(PART,OUT,StandardCopyOption.ATOMIC_MOVE);
                done=true;
                LogUtils.getLogger().info("QICHENG_TRADE_SURVEY complete: {} columns, no chunk tickets or edits",next);
            }
        }catch(Exception e){done=true;LogUtils.getLogger().error("QICHENG_TRADE_SURVEY stopped after {} samples",next,e);}
    }
}

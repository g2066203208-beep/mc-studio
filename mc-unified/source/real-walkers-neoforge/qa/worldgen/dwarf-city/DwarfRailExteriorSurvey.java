package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Read-only: southern/eastern extension to the measured valley boundary, not the summit. */
@EventBusSubscriber(modid="aeroprobe")
public final class DwarfRailExteriorSurvey {
    private static final boolean ON=Boolean.getBoolean("godone.dwarfRailExteriorSurvey");
    private static final Path ARM=Path.of(".dwarf-rail-exterior-survey");
    private static final Path OUT=Path.of("evidence/dwarf-rail-exterior.tsv");
    private static final Path PART=Path.of("evidence/dwarf-rail-exterior.partial.tsv");
    private static final int X0=-9600,X1=-8000,Z0=8192,Z1=12544,STEP=64;
    private static final int NX=(X1-X0)/STEP+1,N=NX*((Z1-Z0)/STEP+1);
    private static int done;
    private static boolean started,closed;
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(!ON||closed||!Files.isRegularFile(ARM))return;
        var s=e.getServer(); var w=s.overworld();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<100||
            !s.getWorldData().getLevelName().equals("Qicheng")||w.getSeed()!=162601L||w.getHeight()<1000||
            !(w.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator g))return;
        try {
            if(!started){
                if(Files.exists(PART)||Files.exists(OUT)){closed=true;return;}
                Files.writeString(PART,"x\tz\tbaseSolidFloor\tbaseSurface\n",StandardOpenOption.CREATE_NEW);
                started=true;
            }
            if(s.getCurrentSmoothedTickTime()>90)return;
            var shape=LevelHeightAccessor.create(w.getMinBuildHeight(),w.getHeight());
            var random=w.getChunkSource().randomState();
            var out=new StringBuilder();
            long t=System.nanoTime();
            for(int i=0;i<8&&done<N&&(i==0||System.nanoTime()-t<7_000_000L);i++,done++){
                int x=X0+(done%NX)*STEP,z=Z0+(done/NX)*STEP;
                int floor=g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,shape,random)-1;
                int surface=g.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,shape,random)-1;
                out.append(x).append('\t').append(z).append('\t').append(floor).append('\t').append(surface).append('\n');
            }
            if(!out.isEmpty())Files.writeString(PART,out,StandardOpenOption.APPEND);
            if(done==N){
                Files.move(PART,OUT,StandardCopyOption.ATOMIC_MOVE);closed=true;
                LogUtils.getLogger().info("GODONE_DWARF_RAIL_EXTERIOR {} native columns; no candidate chunks loaded",done);
            }
        }catch(Exception ex){closed=true;LogUtils.getLogger().error("GODONE_DWARF_RAIL_EXTERIOR stopped at {}",done,ex);}
    }
    private DwarfRailExteriorSurvey(){}
}

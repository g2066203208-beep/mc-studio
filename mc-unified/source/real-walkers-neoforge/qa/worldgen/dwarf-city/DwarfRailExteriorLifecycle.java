package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Once-and-clean exit for an explicit, scoped same-save survey pass, never normal player sessions. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class DwarfRailExteriorLifecycle {
    private static final boolean TOPO=Boolean.getBoolean("godone.dwarfRailExteriorSurvey")
        && Boolean.getBoolean("godone.dwarfBelowValleyProofClose");
    private static final boolean NATIVE=Boolean.getBoolean("godone.dwarfBelowValleyPilot")
        && Boolean.getBoolean("godone.dwarfBelowValleyProofClose");
    private static final long TIMEOUT=210_000_000_000L;
    private static long joined;
    private static boolean stopping;
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if((!TOPO&&!NATIVE)||stopping)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.getSingleplayerServer()==null||
            !mc.getSingleplayerServer().getWorldData().getLevelName().equals("Qicheng"))return;
        long now=System.nanoTime();if(joined==0L)joined=now;
        boolean topoReady=Files.isRegularFile(Path.of("evidence/dwarf-rail-exterior.tsv"));
        int part=Integer.getInteger("godone.dwarfBelowValleyPilotSection",0);
        boolean nativeReady=Files.isRegularFile(Path.of("evidence/dwarf-below-valley-pilot/section-"+part+".result"));
        if((!TOPO||topoReady)&&(!NATIVE||nativeReady)||now-joined>TIMEOUT){
            stopping=true;
            LogUtils.getLogger().info("GODONE_DWARF_BELOW_VALLEY clean stop; topoReady={} nativeReady={}",topoReady,nativeReady);
            mc.stop();
        }
    }
    private DwarfRailExteriorLifecycle(){}
}

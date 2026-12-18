package dev.realwalkers;

import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;

final class GateQaMetrics {
    private GateQaMetrics(){}
    static boolean enabled(){return Boolean.getBoolean("godone.qa.gateMetrics");}
    static void observe(MinecraftServer server,long start){
        if(server.getTickCount()%20==0)
            LogUtils.getLogger().info("GODONE_GATE_QA tick={} elapsed_us={}",server.getTickCount(),(System.nanoTime()-start)/1_000);
    }
}

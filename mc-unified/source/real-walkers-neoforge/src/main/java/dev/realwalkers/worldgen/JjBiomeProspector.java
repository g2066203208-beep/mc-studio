package dev.realwalkers.worldgen;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.QuartPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="realwalkers")
public final class JjBiomeProspector {
    private static final int STRIDE=256, QUERIES_PER_TICK=96, PROBE_Y=96;
    private static final Map<MinecraftServer,Job> JOBS=new WeakHashMap<>();
    private enum Need { PLAIN, COAST, DEEP_OCEAN, WETLAND }
    private record Candidate(int x,int z,String biome,long distance) {}
    private static final class Job {
        final CommandSourceStack source;
        final ServerLevel level;
        final int x,z,r;
        final Map<Need,Candidate> found=new EnumMap<>(Need.class);
        int at;
        Job(CommandSourceStack source,int r){
            var pos=source.getPosition();
            this.source=source;this.level=source.getLevel();
            this.x=(int)Math.floor(pos.x);this.z=(int)Math.floor(pos.z);this.r=r;
        }
    }
    private JjBiomeProspector() {}
    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        if(!NationSurvey.ENABLED)return;
        event.getDispatcher().register(Commands.literal("jjprospect")
          .requires(s->s.hasPermission(2)&&!s.getServer().isDedicatedServer()
             && s.getLevel().dimension().equals(Level.OVERWORLD)
             && "JJ Nations QA".equals(s.getServer().getWorldData().getLevelName()))
          .then(Commands.argument("radius_blocks",IntegerArgumentType.integer(512,16384))
              .executes(c->start(c.getSource(),IntegerArgumentType.getInteger(c,"radius_blocks"))))
          .then(Commands.literal("stop").executes(c->JOBS.remove(c.getSource().getServer())!=null?1:0)));
    }
    private static int start(CommandSourceStack source,int radius){
        if(JOBS.containsKey(source.getServer()))return 0;
        JOBS.put(source.getServer(),new Job(source,radius/STRIDE));
        source.sendSuccess(()->Component.literal("JJ prospect queued. Noise candidates only; no chunks requested."),false);
        return 1;
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event){JOBS.remove(event.getServer());}
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var server=event.getServer();
        var job=JOBS.get(server);
        if(job==null||server.getCurrentSmoothedTickTime()>45||NationSurvey.collectorBusy(server))return;
        var chunkSource=job.level.getChunkSource();
        var biomes=chunkSource.getGenerator().getBiomeSource();
        var sampler=chunkSource.randomState().sampler();
        int dimension=2*job.r+1, total=dimension*dimension;
        int stop=Math.min(total,job.at+QUERIES_PER_TICK);
        while(job.at<stop){
            int dx=(job.at%dimension-job.r)*STRIDE,dz=(job.at/dimension-job.r)*STRIDE;
            job.at++;
            int x=job.x+dx,z=job.z+dz;
            var biome=biomes.getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock(PROBE_Y),QuartPos.fromBlock(z),sampler);
            var key=biome.unwrapKey().orElse(null);
            if(key==null)continue;
            String id=key.location().toString();
            Need need=switch(id){
                case "minecraft:plains","minecraft:sunflower_plains" -> Need.PLAIN;
                case "minecraft:beach","minecraft:stony_shore","minecraft:snowy_beach" -> Need.COAST;
                case "minecraft:deep_ocean","minecraft:deep_cold_ocean","minecraft:deep_frozen_ocean","minecraft:deep_lukewarm_ocean" -> Need.DEEP_OCEAN;
                case "minecraft:swamp","minecraft:mangrove_swamp" -> Need.WETLAND;
                default -> null;
            };
            if(need==null)continue;
            long dist=(long)dx*dx+(long)dz*dz;
            var prev=job.found.get(need);
            if(prev==null||dist<prev.distance())job.found.put(need,new Candidate(x,z,id,dist));
        }
        if(job.at==total){
            JOBS.remove(server);
            for(Need need:Need.values()){
                var candidate=job.found.get(need);
                String found=candidate==null?"not found on this grid":candidate.x()+", "+candidate.z()+" "+candidate.biome();
                String message="JJ_PROSPECT "+need+" "+found+" samples="+total+" y="+PROBE_Y+" stride="+STRIDE;
                com.mojang.logging.LogUtils.getLogger().info(message);
                job.source.sendSuccess(()->Component.literal(message),false);
            }
        }
    }
}

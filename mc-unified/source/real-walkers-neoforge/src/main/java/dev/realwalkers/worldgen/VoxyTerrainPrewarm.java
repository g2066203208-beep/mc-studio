package dev.realwalkers.worldgen;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * Experimental integrated-server bridge for the pinned Voxy NeoForge release.
 * The server generates real chunks; Voxy's own ingest service snapshots them into
 * the identical client world cache. No player movement, fake terrain or binary edits.
 */
@EventBusSubscriber(modid="realwalkers")
public final class VoxyTerrainPrewarm {
    private static final Logger LOG = LogUtils.getLogger();
    private static final boolean ENABLED = Boolean.getBoolean("realwalkers.qaVoxyPrewarm");
    private static final boolean AUTO_FRONT = Boolean.getBoolean("realwalkers.qaVoxyAutoFront");
    private static final int FRONT_END = 25, STABLE_TICKS = 300;
    private static final int CHUNK_TIMEOUT = 440, ISSUE_GAP = 10, MAX_VOXY_QUEUE = 256;
    private static final int MIN_GAP = 10, MAX_GAP = 72, MAX_RADIUS = 2, MAX_JOB_TICKS = 3600;
    private static final TicketType<Long> TICKET =
        TicketType.create("realwalkers_voxy_prewarm", Comparator.<Long>naturalOrder(), CHUNK_TIMEOUT + 20);
    private static volatile ClientScene scene;
    private static volatile Bridge bridge;
    private static volatile boolean unavailable;
    private static Job job;
    private static AutoView lastView, lastIssued;
    private static long stableSince;
    private record AutoView(MinecraftServer server, UUID owner, ChunkPos origin, Direction heading) {}

    private record ClientScene(MinecraftServer server, Object id) {}
    private record Bridge(Method identify, Method ingest, Method instance, Method service, Method count) {}
    private static final class Job {
        final ServerLevel level;
        final UUID owner;
        final ChunkPos origin;
        final Deque<ChunkPos> pending;
        final long start;
        ChunkPos active;
        long requested, next;
        int accepted, failed;
        Job(ServerLevel level, UUID owner, ChunkPos origin, Deque<ChunkPos> pending, long start) {
            this.level=level; this.owner=owner; this.origin=origin; this.pending=pending; this.start=start;
        }
    }
    private VoxyTerrainPrewarm() {}

    private static Bridge bind() {
        if (unavailable) return null;
        if (bridge != null) return bridge;
        synchronized (VoxyTerrainPrewarm.class) {
            if (unavailable) return null;
        if (bridge != null) return bridge;
            if (!ModList.get().getModContainerById("voxy")
                .map(m -> m.getModInfo().getVersion().toString().equals("0.6.0")).orElse(false)) {
                unavailable=true;
                return null;
            }
            try {
                Class<?> id=Class.forName("me.cortex.voxy.commonImpl.WorldIdentifier");
                Class<?> ingest=Class.forName("me.cortex.voxy.common.world.service.VoxelIngestService");
                Class<?> common=Class.forName("me.cortex.voxy.commonImpl.VoxyCommon");
                Class<?> runtime=Class.forName("me.cortex.voxy.commonImpl.VoxyInstance");
                bridge=new Bridge(id.getMethod("of",Level.class),
                    ingest.getMethod("tryIngestChunk",id,LevelChunk.class), common.getMethod("getInstance"),
                    runtime.getMethod("getIngestService"), ingest.getMethod("getTaskCount"));
                return bridge;
            } catch (ReflectiveOperationException | LinkageError error) {
                unavailable=true;
                LOG.warn("[Voxy Prewarm] Optional API unavailable: {}",error.toString());
                return null;
            }
        }
    }

    @EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
    public static final class ClientSampler {
        @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
            if (!ENABLED) return;
            Minecraft mc=Minecraft.getInstance();
            MinecraftServer server=mc.getSingleplayerServer();
            if (server==null || mc.level==null || !mc.level.dimension().equals(Level.OVERWORLD)) {
                scene=null;
                return;
            }
            Bridge api=bind();
            if (api==null) return;
            try {
                Object id=api.identify.invoke(null,mc.level);
                scene=id==null ? null : new ClientScene(server,id);
            } catch (ReflectiveOperationException | LinkageError error) {
                scene=null;
                unavailable=true;
                LOG.warn("[Voxy Prewarm] Cannot identify client world: {}",error.toString());
            }
        }
    }

    @SubscribeEvent public static void command(RegisterCommandsEvent event) {
        if (!ENABLED) return;
        event.getDispatcher().register(Commands.literal("voxylodqa")
            .requires(s->s.hasPermission(2)&&s.getPlayer()!=null&&allowed(s.getLevel()))
            .then(Commands.literal("start")
                .then(Commands.argument("chunkX",IntegerArgumentType.integer(-1_875_000,1_875_000))
                .then(Commands.argument("chunkZ",IntegerArgumentType.integer(-1_875_000,1_875_000))
                .then(Commands.argument("radius",IntegerArgumentType.integer(0,MAX_RADIUS))
                .executes(c->start(c.getSource(), IntegerArgumentType.getInteger(c,"chunkX"),
                    IntegerArgumentType.getInteger(c,"chunkZ"),IntegerArgumentType.getInteger(c,"radius")))))))
            .then(Commands.literal("cancel").executes(c->{
                if(job==null || !job.owner.equals(c.getSource().getPlayer().getUUID())) return 0;
                finish("cancelled"); return 1;
            }))
            .then(Commands.literal("status").executes(c->say(c.getSource(),job==null ? "Idle" :
                "accepted="+job.accepted+", failed="+job.failed+", waiting="+job.pending.size()+", active="+job.active))));
    }
    private static boolean allowed(ServerLevel level) {
        MinecraftServer s=level.getServer();
        return !s.isDedicatedServer() && level.dimension().equals(Level.OVERWORLD)
            && "JJ Nations QA".equals(s.getWorldData().getLevelName());
    }
    private static int distance(ChunkPos a,ChunkPos b) {
        return Math.max(Math.abs(a.x-b.x),Math.abs(a.z-b.z));
    }
    private static int start(CommandSourceStack s,int x,int z,int radius) {
        if (job!=null) return say(s,"A tile is already queued");
        Bridge api=bind();
        if (api==null || scene==null || scene.server!=s.getServer()) return say(s,"Voxy 0.6.0 client cache not ready");
        ChunkPos origin=s.getPlayer().chunkPosition();
        var points=new ArrayDeque<ChunkPos>();
        for (int ring=0;ring<=radius;ring++) for(int dx=-ring;dx<=ring;dx++) for(int dz=-ring;dz<=ring;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=ring) continue;
            ChunkPos p=new ChunkPos(x+dx,z+dz);
            int gap=distance(origin,p);
            if(gap<MIN_GAP || gap>MAX_GAP || !s.getLevel().getWorldBorder().isWithinBounds(p))
                return say(s,"Tile must be 10–72 chunks from the stationary viewer and within the world border");
            points.addLast(p);
        }
        job=new Job(s.getLevel(),s.getPlayer().getUUID(),origin,points,s.getServer().getTickCount());
        LOG.info("[Voxy Prewarm] queued {} target chunks, center [{}, {}], viewer {}",points.size(),x,z,origin);
        return say(s,"Queued "+points.size()+" chunks. This does not move the player.");
    }
    private static int say(CommandSourceStack s,String message) {
        s.sendSuccess(()->Component.literal("[Voxy Prewarm] "+message),false);
        return 1;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        MinecraftServer server=event.getServer();
        long now=server.getTickCount();
        if(job==null && ENABLED && AUTO_FRONT && now%10==0) considerFront(server,now);
        Job j=job;
        if (j==null || j.level.getServer()!=server) return;
        var player=server.getPlayerList().getPlayer(j.owner);
        ClientScene c=scene;
        if(!allowed(j.level)||player==null||player.serverLevel()!=j.level||distance(player.chunkPosition(),j.origin)>1
            ||c==null||c.server!=server||now-j.start>MAX_JOB_TICKS) {
            finish("viewer or world changed, or time budget ended"); return;
        }
        var chunks=j.level.getChunkSource();
        try {
            Bridge api=bridge;
            if (api==null || !c.id.equals(api.identify.invoke(null,j.level))) {
                finish("Voxy world identifiers differ"); return;
            }
            Object instance=api.instance.invoke(null);
            if(instance==null) {finish("Voxy engine stopped"); return;}
            int outstanding=(Integer)api.count.invoke(api.service.invoke(instance));
            boolean busy=outstanding>=MAX_VOXY_QUEUE || server.getCurrentSmoothedTickTime()>47;
            if(j.active!=null) {
                ChunkPos p=j.active;
                // Never request a synchronously resolved future or read incomplete generation data.
                LevelChunk loaded=chunks.getChunkNow(p.x,p.z);
                if(loaded!=null && loaded.isLightCorrect() && !busy &&
                    Boolean.TRUE.equals(api.ingest.invoke(null,c.id,loaded))) {
                    ++j.accepted;
                    LOG.info("[Voxy Prewarm] ingested {} outside player view; accepted={}",p,j.accepted);
                    release(j); j.next=now+ISSUE_GAP;
                } else if(now-j.requested>=CHUNK_TIMEOUT) {
                    ++j.failed;
                    LOG.warn("[Voxy Prewarm] timed out waiting for terrain, light or capacity at {}",p);
                    release(j); j.next=now+ISSUE_GAP;
                }
            }
            if (j.active==null && j.pending.isEmpty()) {finish("done"); return;}
            if (j.active==null && !busy && now>=j.next) {
                j.active=j.pending.removeFirst(); j.requested=now;
                chunks.addRegionTicket(TICKET,j.active,0,j.active.toLong());
                LOG.info("[Voxy Prewarm] requested {} at tick {}",j.active,now);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            LOG.warn("[Voxy Prewarm] stopped safely: {}",error.toString());
            finish("ingest API error");
        }
    }
    private static void considerFront(MinecraftServer server,long now) {
        ClientScene c=scene;
        if(c==null || c.server!=server || server.getPlayerList().getPlayers().size()!=1) return;
        ServerPlayer player=server.getPlayerList().getPlayers().getFirst();
        ServerLevel level=player.serverLevel();
        if(!allowed(level) || player.getDeltaMovement().horizontalDistanceSqr()>0.005) {
            lastView=null; return;
        }
        AutoView next=new AutoView(server,player.getUUID(),player.chunkPosition(),player.getDirection());
        if(!next.equals(lastView)) {
            lastView=next; stableSince=now; return;
        }
        if(now-stableSince<STABLE_TICKS || (lastIssued!=null && lastIssued.server==server &&
            next.owner.equals(lastIssued.owner) && next.heading==lastIssued.heading &&
            distance(next.origin,lastIssued.origin)<4)) return;
        int first=Math.max(2,server.getPlayerList().getViewDistance()+1);
        if(first>FRONT_END) return;
        int dx=next.heading.getStepX(),dz=next.heading.getStepZ();
        var pending=new ArrayDeque<ChunkPos>();
        // Fill three adjacent lanes from the already visible edge outwards, not isolated far islands.
        for(int step=first;step<=FRONT_END;step++) for(int side : new int[]{0,-1,1}) {
            var p=new ChunkPos(next.origin.x+dx*step-dz*side,next.origin.z+dz*step+dx*side);
            if(level.getWorldBorder().isWithinBounds(p)) pending.addLast(p);
        }
        if(pending.isEmpty()) return;
        lastIssued=next;
        job=new Job(level,next.owner,next.origin,pending,now);
        LOG.info("[Voxy Prewarm] automatic {} corridor: {} chunks, {} to {} ahead, viewer {}",
            next.heading,pending.size(),first,FRONT_END,next.origin);
    }
    private static void release(Job j) {
        if(j.active==null) return;
        ChunkPos p=j.active;
        j.active=null;
        j.level.getChunkSource().removeRegionTicket(TICKET,p,0,p.toLong());
    }
    private static void finish(String reason) {
        Job j=job;
        if(j==null) return;
        job=null;
        release(j);
        String text="ended: "+reason+", accepted="+j.accepted+", failed="+j.failed+", remaining="+j.pending.size();
        LOG.info("[Voxy Prewarm] {}",text);
        var player=j.level.getServer().getPlayerList().getPlayer(j.owner);
        if(player!=null) player.sendSystemMessage(Component.literal("[Voxy Prewarm] "+text));
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e) {
        if (job!=null && job.level.getServer()==e.getServer()) finish("server stopping");
        if(lastView!=null && lastView.server==e.getServer()) lastView=null;
        if(lastIssued!=null && lastIssued.server==e.getServer()) lastIssued=null;
    }
}

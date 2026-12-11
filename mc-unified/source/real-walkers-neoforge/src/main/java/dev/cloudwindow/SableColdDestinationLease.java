package dev.cloudwindow;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Route-owned nonblocking lease. A cold-world QA entry never depends on a destination player. */
final class SableColdDestinationLease implements AutoCloseable {
    enum State { WAITING, READY, EXPIRED }
    private static final int ENTITY_RANGE=2,MAX_CHUNKS=64,MAX_TICKS=200;
    private static final TicketType<UUID> TICKET=TicketType.create("realwalkers_sable_cold_target",UUID::compareTo,220);
    private final ServerLevel world;
    private final UUID route=UUID.randomUUID();
    private final ArrayList<ChunkPos> owned=new ArrayList<>();
    private final long expires;
    private final int deckY;
    private boolean closed;

    /** hullFootprint must already cover swept ship+exit footprint in destination-world coordinates. */
    SableColdDestinationLease(ServerLevel target,List<ChunkPos> hullFootprint,ChunkPos coldProbe,int deckY){
        world=target;requireServerThread();
        var chunks=hullFootprint.stream().distinct().toList();
        if(chunks.isEmpty()||chunks.size()>MAX_CHUNKS||!chunks.contains(coldProbe)||!alone()
            ||world.getChunkSource().getChunkNow(coldProbe.x,coldProbe.z)!=null
            ||world.areEntitiesLoaded(coldProbe.toLong())
            ||world.isPositionEntityTicking(coldProbe.getMiddleBlockPosition(deckY)))
            throw new IllegalArgumentException("not a cold, player-free bounded test footprint");
        this.deckY=deckY;expires=target.getGameTime()+MAX_TICKS;
        try {
            for(var chunk:chunks){
                owned.add(chunk);
                world.getChunkSource().addRegionTicket(TICKET,chunk,ENTITY_RANGE,route,false);
            }
            world.resetEmptyTime();
        }catch(RuntimeException e){close();throw e;}
    }
    State poll(BooleanSupplier stillOpen){
        requireServerThread();
        if(closed)return State.EXPIRED;
        try {
            if(world.getGameTime()>=expires||!stillOpen.getAsBoolean()||!alone()){
                close();return State.EXPIRED;
            }
            // A chunk ticket alone is not the dimension-level empty-world ticking wakeup.
            world.resetEmptyTime();
            for(var chunk:owned){
                var cache=world.getChunkSource();
                var holder=cache.chunkMap.getVisibleChunkIfPresent(chunk.toLong());
                if(holder==null||!holder.getEntityTickingChunkFuture().getNow(ChunkHolder.UNLOADED_LEVEL_CHUNK).isSuccess()
                    ||cache.getChunkNow(chunk.x,chunk.z)==null||!world.areEntitiesLoaded(chunk.toLong())
                    ||!world.isPositionEntityTicking(chunk.getMiddleBlockPosition(deckY)))return State.WAITING;
            }
            return State.READY;
        }catch(RuntimeException e){close();throw e;}
    }
    boolean alone(){return world.players().isEmpty()&&!ForcedChunkManager.hasForcedChunks(world);}
    private void requireServerThread(){if(!world.getServer().isSameThread())throw new IllegalStateException("not server tick thread");}
    @Override public void close(){
        requireServerThread();
        if(closed)return;
        closed=true;
        for(var chunk:owned)world.getChunkSource().removeRegionTicket(TICKET,chunk,ENTITY_RANGE,route,false);
        owned.clear();
    }
}

package angelgate;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Queues a bounded skylight refresh for existing Heaven roofs; never loads chunks or edits the building. */
@EventBusSubscriber(modid="realwalkers")
public final class HeavenCloudRelight {
    private static final int COLUMNS_PER_TICK=64;
    private static final Map<ServerLevel,QueueState> QUEUES=new WeakHashMap<>();
    private record Job(ChunkPos pos,int next) {}
    private static final class QueueState {
        final ArrayDeque<Job> jobs=new ArrayDeque<>();
        final LongOpenHashSet known=new LongOpenHashSet();
    }
    @SubscribeEvent public static void loaded(ChunkEvent.Load e){
        if(!(e.getLevel() instanceof ServerLevel level)||!level.dimension().equals(Gate.HEAVEN)
            ||!(e.getChunk() instanceof LevelChunk chunk))return;
        var queue=QUEUES.computeIfAbsent(level,k->new QueueState());
        var pos=chunk.getPos();
        if(queue.known.add(pos.toLong()))queue.jobs.addLast(new Job(pos,0));
    }
    @SubscribeEvent public static void tick(LevelTickEvent.Post e){
        if(!(e.getLevel() instanceof ServerLevel level))return;
        var state=QUEUES.get(level);
        if(state==null||state.jobs.isEmpty())return;
        var job=state.jobs.removeFirst();
        var chunk=level.getChunkSource().getChunkNow(job.pos.x,job.pos.z);
        if(chunk==null){state.known.remove(job.pos.toLong());return;}
        var light=level.getChunkSource().getLightEngine();
        var p=new BlockPos.MutableBlockPos();
        int end=Math.min(256,job.next+COLUMNS_PER_TICK);
        for(int i=job.next;i<end;i++){
            int x=i&15,z=i>>4;
            int y=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
            p.set(job.pos.getMinBlockX()+x,y,job.pos.getMinBlockZ()+z);
            if(chunk.getBlockState(p).is(Gate.CLOUD_BLOCK.get()))light.checkBlock(p.immutable());
        }
        if(end<256)state.jobs.addFirst(new Job(job.pos,end));
    }
}

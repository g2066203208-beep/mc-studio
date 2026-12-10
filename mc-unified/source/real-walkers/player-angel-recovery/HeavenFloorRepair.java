package dev.realwalkers;

import angelgate.Gate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.PriorityQueue;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Mends only removed native cloud-floor cells; it never rewrites placed construction. */
@EventBusSubscriber(modid="realwalkers")
public final class HeavenFloorRepair {
    private static final int DELAY=60, MAX_PER_TICK=20;
    private static final WeakHashMap<ServerLevel,Queue> worldQueues=new WeakHashMap<>();
    private record Repair(BlockPos pos,long at){}
    private static final class Queue {
        final PriorityQueue<Repair> work=new PriorityQueue<>(Comparator.comparingLong(Repair::at));
        final HashSet<BlockPos> pending=new HashSet<>();
    }
    private HeavenFloorRepair(){}
    private static boolean floor(int y){return y==Gate.HEAVEN_FLOOR||y==Gate.HEAVEN_FLOOR-1;}
    private static void schedule(ServerLevel level,BlockPos pos){
        if(!floor(pos.getY())||!level.getBlockState(pos).is(Gate.CLOUD_BLOCK.get()))return;
        Queue queue=worldQueues.computeIfAbsent(level,k->new Queue());
        var key=pos.immutable();
        if(queue.pending.add(key))queue.work.add(new Repair(key,level.getGameTime()+DELAY));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void breakFloor(BlockEvent.BreakEvent event){
        if(event.getLevel() instanceof ServerLevel level&&level.dimension().equals(Gate.HEAVEN))schedule(level,event.getPos());
    }
    @SubscribeEvent
    public static void blastFloor(ExplosionEvent.Detonate event){
        if(event.getLevel() instanceof ServerLevel level&&level.dimension().equals(Gate.HEAVEN))
            for(var pos:event.getAffectedBlocks())schedule(level,pos);
    }
    @SubscribeEvent
    public static void fill(LevelTickEvent.Post event){
        if(!(event.getLevel() instanceof ServerLevel level)||!level.dimension().equals(Gate.HEAVEN))return;
        Queue queue=worldQueues.get(level);
        if(queue==null)return;
        long now=level.getGameTime();
        for(int i=0;i<MAX_PER_TICK&&!queue.work.isEmpty()&&queue.work.peek().at<=now;i++){
            Repair next=queue.work.remove();
            if(!level.hasChunkAt(next.pos)){
                queue.work.add(new Repair(next.pos,now+200));continue;
            }
            queue.pending.remove(next.pos);
            if(level.isEmptyBlock(next.pos)){
                level.setBlock(next.pos,Gate.CLOUD_BLOCK.get().defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                if(Boolean.getBoolean("realwalkers.heaven.traceRepair"))
                    com.mojang.logging.LogUtils.getLogger().info("HEAVEN_FLOOR repaired {}",next.pos);
            }
        }
        if(queue.work.isEmpty())worldQueues.remove(level);
    }
}

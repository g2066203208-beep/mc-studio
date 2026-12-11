package dev.realwalkers;

import com.mojang.logging.LogUtils;
import dev.realwalkers.worldgen.RoadFootpath;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** Short-lived QA fixture; the same Walker navigation used by settlement commutes does the moving. */
public final class NationWalkerProbe {
    private final Walker walker;
    private final List<BlockPos> points;
    private final Set<ChunkPos> corridor;
    private final CommandSourceStack source;
    private int next=1, gained, retry, endDelay;
    private boolean finished;
    private final long deadline;

    private NationWalkerProbe(CommandSourceStack source, Walker walker, List<BlockPos> points) {
        this.source=source; this.walker=walker; this.points=points;
        corridor=points.stream().map(ChunkPos::new).collect(Collectors.toUnmodifiableSet());
        deadline=source.getLevel().getGameTime()+760;
    }

    public static NationWalkerProbe start(CommandSourceStack source, List<RoadFootpath.Point> route) {
        var level=source.getLevel();
        if(level.getServer().isDedicatedServer() || route.size()<2 || route.size()>97) return null;
        var points=route.stream().map(p->new BlockPos(p.x(),p.y(),p.z())).toList();
        if(points.stream().anyMatch(p->!level.getWorldBorder().isWithinBounds(p)
            ||level.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)==null))return null;
        var first=points.getFirst();
        Walker walker=Walkers.TYPE.get().create(level);
        if(walker==null)return null;
        walker.moveTo(first.getX()+.5,first.getY(),first.getZ()+.5,-90,0);
        walker.setCustomName(Component.literal("Trail Surveyor"));
        walker.setCustomNameVisible(true);
        if(!level.noCollision(walker,walker.getBoundingBox())||!level.addFreshEntity(walker))return null;
        source.sendSuccess(()->Component.literal("Trail Surveyor walking " + (points.size()-1)
            + " verified steps independently. No blocks placed."),false);
        LogUtils.getLogger().info("[Nation Walker] started id={} steps={} origin={}",walker.getUUID(),points.size()-1,first);
        return new NationWalkerProbe(source,walker,points);
    }

    public boolean tick(ServerLevel level) {
        if(finished) {
            if(--endDelay>0)return false;
            discard();
            return true;
        }
        if(walker.isRemoved()||!walker.isAlive()||walker.level()!=level||!corridor.contains(walker.chunkPosition())
            ||level.getGameTime()>=deadline) {
            finish(false,"entity unavailable, outside corridor, or whole-trail timeout");
            return false;
        }
        var dest=points.get(next);
        if(level.getChunkSource().getChunkNow(dest.getX()>>4,dest.getZ()>>4)==null) {
            finish(false,"next waypoint chunk is no longer loaded"); return false;
        }
        if(walker.blockPosition().getX()==dest.getX() && walker.blockPosition().getZ()==dest.getZ()
            && Math.abs(walker.getY()-dest.getY())<.45 && walker.onGround()) {
            gained++;
            LogUtils.getLogger().info("[Nation Walker] reached step={} target={} actual={}",gained,dest,walker.position());
            if(++next==points.size()) finish(true,"full native walk");
            else {retry=0;walker.getNavigation().stop();}
        } else if(retry>0) {
            if(--retry==0)finish(false,"navigation did not reach " + dest.toShortString());
        } else if(walker.onGround()) {
            if(walker.commuteTarget(dest,corridor,false))retry=70;
            else finish(false,"no native path to " + dest.toShortString());
        }
        return false;
    }
    private void finish(boolean passed,String reason) {
        finished=true; endDelay=65;
        walker.getNavigation().stop();
        String message="Trail Surveyor "+(passed?"finished ":"stopped after ")+gained+"/"+(points.size()-1)+" steps: "+reason;
        if(passed)source.sendSuccess(()->Component.literal(message),false);else source.sendFailure(Component.literal(message));
        LogUtils.getLogger().info("[Nation Walker] finished={}, reached={}/{}, reason={}, actual={}",
            passed,gained,points.size()-1,reason,walker.position());
    }
    public void discard() { if(!walker.isRemoved())walker.discard(); }
}

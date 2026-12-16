package dev.realwalkers.territory;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="realwalkers")
public final class FactionRoadJourneyShowcase {
    public static final int X=-366,Z=202,Y=64;
    private static final Set<Long> FINISHED=new HashSet<>();
    private static ServerLevel last;
    private FactionRoadJourneyShowcase(){}
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        if(!Boolean.getBoolean("godone.roadJourneyShowcase"))return;
        var server=event.getServer();var l=server.overworld();
        if(!"Godone 超平坦".equals(server.getWorldData().getLevelName())||
           !l.dimension().equals(Level.OVERWORLD)||!(l.getChunkSource().getGenerator() instanceof FlatLevelSource))return;
        if(last!=l){last=l;FINISHED.clear();}
        int budget=3;
        for(int cx=(X+FactionRoadJourney.FIRST)>>4;cx<=(X+FactionRoadJourney.END-1)>>4;cx++)for(int cz=(Z-26)>>4;cz<=(Z+26)>>4;cz++){
            long key=ChunkPos.asLong(cx,cz);
            if(FINISHED.contains(key)||l.getChunkSource().getChunkNow(cx,cz)==null)continue;
            FINISHED.add(key);
            int placed=0;
            for(int x=Math.max(X+FactionRoadJourney.FIRST,cx*16);x<Math.min(X+FactionRoadJourney.END,cx*16+16);x++)
                for(int z=Math.max(Z-26,cz*16);z<=Math.min(Z+26,cz*16+15);z++){
                    int s=x-X,d=z-Z,center=FactionRoadJourney.center(s),lane=d-center;
                    // Protect other placements. Only virgin grass in this reserved showcase is eligible.
                    var p=new BlockPos(x,Y,z);var base=l.getBlockState(p);
                    if(!base.is(Blocks.GRASS_BLOCK)||!l.getBlockState(p.above()).isAir()||
                       !l.getBlockState(p.above(2)).isAir()||!l.getBlockState(p.above(3)).isAir())continue;
                    var tile=FactionRoadJourney.road(s,lane,x,z,l.getSeed());
                    boolean canal=FactionRoadJourney.water(s,d);
                    boolean sand=FactionRoadJourney.sandApron(s,d,l.getSeed());
                    if(canal){
                        var under=p.below();
                        if(!l.getBlockState(under).is(Blocks.DIRT))continue;
                        l.setBlock(under,Blocks.WATER.defaultBlockState(),3);
                        if(tile==null){l.setBlock(p,Blocks.AIR.defaultBlockState(),3);placed++;continue;}
                    }
                    if(tile==null&&sand)tile=FactionRoadMaterials.Tile.SAND;
                    if(tile==null)continue;
                    if((tile==FactionRoadMaterials.Tile.SAND||tile==FactionRoadMaterials.Tile.GRAVEL)&&!l.getBlockState(p.below()).isFaceSturdy(l,p.below(),net.minecraft.core.Direction.UP))continue;
                    if(l.setBlock(p,FactionRoadSurface.block(tile,true),3))placed++;
                }
            if(placed>0&&FINISHED.size()%5==0)com.mojang.logging.LogUtils.getLogger().info("GODONE_ROAD_JOURNEY_CHUNKS count={}",FINISHED.size());
            if(--budget==0)return;
        }
    }
}

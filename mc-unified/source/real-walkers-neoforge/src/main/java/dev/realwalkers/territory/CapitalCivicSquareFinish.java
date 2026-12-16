package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Delineate the surveyed market square without installing obstacles in its carriage turning area. */
final class CapitalCivicSquareFinish {
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private CapitalCivicSquareFinish(){}
    static int begin(ServerLevel l){
        var g=CapitalInteriorSurvey.geometry(l).orElseThrow();
        var c=g.plaza();
        var chunk=l.getChunkSource().getChunkNow(c.x(),c.z());
        if(chunk==null){CapitalBuildPipeline.retry(l.getServer());return 0;}
        int y=g.ward().core()-1;
        var paved=new LinkedHashMap<BlockPos,BlockState>();
        for(int u=0;u<16;u++)for(int v=0;v<16;v++){
            var at=new BlockPos(c.x()*16+u,y,c.z()*16+v);
            var before=chunk.getBlockState(at);
            if(chunk.getBlockEntity(at)!=null||!known(before))return 0;
            for(int h=1;h<=4;h++)if(!chunk.getBlockState(at.above(h)).isAir())return 0;
            if(!g.ward().contains(at.getX()+.5,y+1,at.getZ()+.5))return 0;
            // A level full-block red-brick center, pale stone frame and dark corner inserts.
            // Unlike painted grass, each material is a distinct native paving block.
            int dist=Math.max(Math.abs(2*u-15),Math.abs(2*v-15));
            var state=dist==15?Blocks.POLISHED_ANDESITE:
                dist==13?(u>=5&&u<=10||v>=5&&v<=10?Blocks.BRICKS:Blocks.CHISELED_STONE_BRICKS):
                dist==11?Blocks.SMOOTH_STONE:
                (u+v)%11==0?Blocks.POLISHED_GRANITE:Blocks.BRICKS;
            paved.put(at,state.defaultBlockState());
        }
        int n=0;for(var a:paved.entrySet())
            if(l.setBlock(a.getKey(),a.getValue(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))n++;
        l.getServer().saveEverything(true,false,true);
        CapitalBuildPipeline.completed(l,CapitalBuildPipeline.Stage.MARKET_SQUARE);
        LOG.info("GODONE_CIVIC_SQUARE_SAVED cell={} blockChanges={} clearance=16x16x4",c,n);
        return n;
    }
    private static boolean known(BlockState s){
        return s.is(Blocks.BRICKS)||s.is(Blocks.POLISHED_ANDESITE)||s.is(Blocks.POLISHED_GRANITE)||
               s.is(Blocks.CHISELED_STONE_BRICKS)||s.is(Blocks.COBBLESTONE)||s.is(Blocks.SMOOTH_STONE)||
               s.is(Blocks.STONE_BRICKS)||s.is(Blocks.ANDESITE);
    }
}

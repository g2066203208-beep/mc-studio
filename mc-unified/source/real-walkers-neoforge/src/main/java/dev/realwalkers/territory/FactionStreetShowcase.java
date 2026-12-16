package dev.realwalkers.territory;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Terrain and decoration share the road's original height and layout. */
final class FactionStreetShowcase {
    private static final Map<FactionStreetPlan.Position,FactionStreetPlan.Part> PLAN=FactionStreetPlan.build();
    private FactionStreetShowcase(){}
    static int buildChunk(ServerLevel level,int cx,int cz){
        int added=0;
        int z0=FactionRoadJourneyShowcase.Z+FactionRoadJourney.center(FactionStreetPlan.GATE);
        // Place in height order so rails and pots have their support when ticked.
        for(int y=0;y<=9;y++)for(var e:PLAN.entrySet()){
            var pos=e.getKey();if(pos.rise()!=y)continue;
            int x=FactionRoadJourneyShowcase.X+pos.station(), z=z0+pos.lane();
            if(x>>4!=cx||z>>4!=cz)continue;
            var at=new BlockPos(x,FactionRoadJourneyShowcase.Y+y,z);
            var old=level.getBlockState(at);var next=state(e.getValue());
            if(old.equals(next))continue;
            if(y==0?!(old.is(Blocks.GRASS_BLOCK)&&level.getBlockState(at.above()).isAir()):!old.isAir())continue;
            if(level.setBlock(at,next,3))added++;
        }
        return added;
    }
    private static BlockState state(FactionStreetPlan.Part part){
        Block b=switch(part){
            case STONE->Blocks.STONE_BRICKS;
            case CHISELED->Blocks.CHISELED_STONE_BRICKS;
            case SMOOTH_EDGE->Blocks.POLISHED_ANDESITE;
            case STAIR->Blocks.STONE_BRICK_STAIRS;
            case WALL->Blocks.STONE_BRICK_WALL;
            case TIMBER->Blocks.SPRUCE_PLANKS;
            case TIMBER_TRIM->Blocks.STRIPPED_SPRUCE_LOG;
            case LANTERN->Blocks.LANTERN;
            case PLANTER->Blocks.MOSSY_STONE_BRICKS;
            case SHRUB->Blocks.POTTED_AZALEA;
            case FLOWERING_SHRUB->Blocks.POTTED_FLOWERING_AZALEA;
            case RED_FLOWER->Blocks.POTTED_RED_TULIP;
            case WHITE_FLOWER->Blocks.POTTED_OXEYE_DAISY;
            case HEDGE->Blocks.AZALEA_LEAVES;
        };
        var s=b.defaultBlockState();
        if(part==FactionStreetPlan.Part.TIMBER_TRIM)return s.setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        if(part==FactionStreetPlan.Part.HEDGE)return s.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT,true);
        return s;
    }
}

package dev.realwalkers.worldgen;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Material-only street modules; never lays a slab, curb or obstacle in a travel lane. */
final class ChunmingStreetFinish {
    static final int REVISION = 40;
    private ChunmingStreetFinish() {}

    static Block paving(long seed,int x,int z,int rank,boolean verge,boolean square) {
        int grain = value(seed,x,z);
        int joint = Math.floorMod((x + Math.floorDiv(z,3)*2), 5);
        return switch(rank) {
            case 4 -> square
                ? (verge ? Blocks.BRICKS : joint==0 ? Blocks.STONE_BRICKS : grain<4 ? Blocks.ANDESITE : Blocks.STONE)
                : (verge ? (grain<3 ? Blocks.COBBLESTONE : Blocks.ANDESITE)
                    : joint==0 && grain<7 ? Blocks.STONE_BRICKS : grain<3 ? Blocks.ANDESITE : Blocks.STONE);
            case 3 -> verge ? (grain<4 ? Blocks.GRAVEL : Blocks.COBBLESTONE)
                : grain<3 ? Blocks.ANDESITE : grain<5 ? Blocks.STONE : Blocks.COBBLESTONE;
            case 2 -> verge ? (grain<3 ? Blocks.GRAVEL : Blocks.COARSE_DIRT)
                : grain<3 ? Blocks.GRAVEL : grain<6 ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD;
            default -> grain<3 ? Blocks.GRAVEL : grain<5 ? Blocks.PACKED_MUD : Blocks.COARSE_DIRT;
        };
    }

    /** World-coordinate interleave makes the stone-to-earth transition span the entire apron. */
    static Block gateApproach(long seed,int x,int z,int run,int lateral) {
        int grain=value(seed,x,z);
        if(run<6) return paving(seed,x,z,4,lateral>=5,false);
        if(run<25 && (25-run)*8 > grain*19+Math.max(0,lateral-2)*12)
            return grain<4 || lateral>=4 ? Blocks.COBBLESTONE : Blocks.ANDESITE;
        return paving(seed,x,z,2,lateral>=4,false);
    }

    static boolean verge(byte[] mask,int x,int z) {
        return (x>0  && mask[z*16+x-1]==0) || (x<15 && mask[z*16+x+1]==0)
            || (z>0  && mask[(z-1)*16+x]==0) || (z<15 && mask[(z+1)*16+x]==0);
    }

    private static int value(long seed,int x,int z) {
        long patch = ClaimCityLayout.style(seed^0x4d21457L,Math.floorDiv(x,4),Math.floorDiv(z,4),0);
        long fine = ClaimCityLayout.style(seed^0x28e392bL,x,z,0);
        return (int)((patch&3)*2 + (fine&3));
    }
}

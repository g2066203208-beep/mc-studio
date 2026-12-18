package dev.realwalkers.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/** Quiet pedestrian rest stops on otherwise empty junction corners. Public lanes stay open. */
final class NeighborhoodPocket {
    static final int REVISION=42;
    private NeighborhoodPocket(){}

    static boolean access(dev.realwalkers.territory.TerritoryHundredPlan.Claim claim,int x,int z,long seed,
                          int faction,CityFirstLayout.Parcel lot,int revision) {
        if(faction!=0||lot.use()!=CityFirstLayout.Use.GARDEN||lot.faceX()==0&&lot.faceZ()==0)return false;
        if(ClaimCityLayout.edge(claim,x,z)!=0)return false;
        var left=ClaimCityLayout.parcel(claim,x+lot.faceZ(),z-lot.faceX(),seed,faction,FamilyHomestead.COURTYARD_REVISION);
        var right=ClaimCityLayout.parcel(claim,x-lot.faceZ(),z+lot.faceX(),seed,faction,FamilyHomestead.COURTYARD_REVISION);
        return left.use()==CityFirstLayout.Use.STREET&&right.use()==CityFirstLayout.Use.GARDEN
            ||right.use()==CityFirstLayout.Use.STREET&&left.use()==CityFirstLayout.Use.GARDEN;
    }

    static void build(ChunkAccess c,int floor,CityFirstLayout.Parcel lot) {
        var turn=ResidentialArchitecture.facing(lot);
        var cp=c.getPos();
        int x=cp.getMinBlockX(),z=cp.getMinBlockZ();
        // Refuse rough terrain, water, trees, boulders, or a compartment whose entrance would be inaccessible.
        for(int u=4;u<=11;u++)for(int v=0;v<=7;v++){
            if(v<4&&(u<6||u>10))continue;
            int deck=floor+Math.min(3,v/2);
            var p=ResidentialArchitecture.world(x,deck,z,u,v,turn);
            int top=c.getHeight(Heightmap.Types.WORLD_SURFACE_WG,p.getX()&15,p.getZ()&15);
            while(top>deck-2&&softCover(c,new BlockPos(p.getX(),top,p.getZ())))top--;
            var ground=c.getBlockState(new BlockPos(p.getX(),top,p.getZ()));
            if(Math.abs(top-deck)>1||!ground.is(BlockTags.DIRT)&&!ground.is(Blocks.GRAVEL))return;
            for(int h=Math.max(deck+1,top+1);h<=deck+3;h++)if(!softCover(c,new BlockPos(p.getX(),h,p.getZ())))return;
        }
        for(int v=0;v<=7;v++)for(int u=4;u<=11;u++){
            if(v<4&&(u<6||u>10))continue;
            int deck=floor+Math.min(3,v/2);
            var p=ResidentialArchitecture.world(x,deck,z,u,v,turn);
            if(c.getBlockState(p.below()).isAir())c.setBlockState(p.below(),Blocks.DIRT.defaultBlockState(),false);
            c.setBlockState(p,(v>=4&&(u==4||u==11||v==7)?Blocks.MOSS_BLOCK:
                (u+v)%5==0?Blocks.COBBLESTONE:Blocks.GRAVEL).defaultBlockState(),false);
            for(int h=1;h<=2;h++)c.setBlockState(p.above(h),Blocks.AIR.defaultBlockState(),false);
        }
        for(int u:new int[]{4,11})for(int v:new int[]{4,6,7}){
            var p=ResidentialArchitecture.world(x,floor+1+Math.min(3,v/2),z,u,v,turn);
            c.setBlockState(p,(v==6?Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true):
                 v==4?Blocks.LILY_OF_THE_VALLEY.defaultBlockState():Blocks.AZURE_BLUET.defaultBlockState()),false);
        }
        for(int u=6;u<=7;u++){
            var p=ResidentialArchitecture.world(x,floor+4,z,u,6,turn);
            c.setBlockState(p,Blocks.DARK_OAK_STAIRS.defaultBlockState().rotate(turn),false);
        }
        Heightmap.primeHeightmaps(c,java.util.EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
    }
    private static boolean softCover(ChunkAccess c,BlockPos p){
        var b=c.getBlockState(p);
        return b.isAir()||b.is(Blocks.SHORT_GRASS)||b.is(Blocks.TALL_GRASS)||b.is(Blocks.SNOW)||b.is(BlockTags.FLOWERS);
    }
}

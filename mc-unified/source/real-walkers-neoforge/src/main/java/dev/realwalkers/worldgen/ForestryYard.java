package dev.realwalkers.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;

/** A forest-edge workshop with a three-block working aisle; incoming logs and outgoing stock live on opposite sides. */
final class ForestryYard {
    static final int REVISION=36;
    private ForestryYard(){}
    record Site(ChunkPos lot,Direction out){
        int centerX(){return lot.getMinBlockX()+8+8*out.getStepX()-(out==Direction.EAST?1:0);}
        int centerZ(){return lot.getMinBlockZ()+8+8*out.getStepZ()-(out==Direction.SOUTH?1:0);}
        int u(int x,int z){Direction side=out.getClockWise();return (x-centerX())*side.getStepX()+(z-centerZ())*side.getStepZ();}
        int v(int x,int z){return -(x-centerX())*out.getStepX()-(z-centerZ())*out.getStepZ();}
        boolean reserves(int x,int z){return (x>>4)==lot.x&&(z>>4)==lot.z&&Math.abs(u(x,z))<=6&&v(x,z)<=14;}
        BlockPos at(int u,int v,int y){
            var side=out.getClockWise();return new BlockPos(centerX()+side.getStepX()*u-out.getStepX()*v,y,
                centerZ()+side.getStepZ()*u-out.getStepZ()*v);
        }
    }
    static Site find(SpringLandscape landscape,OldTownRoadPlan roads){
        if(landscape==null||landscape.forest==null)return null;
        var forest=landscape.forest;
        Site best=null;long bestRank=Long.MAX_VALUE;
        for(var lot:forest.lots())for(var facing:new Direction[]{Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST}){
            if(forest.owns(lot.x+facing.getStepX(),lot.z+facing.getStepZ()))continue;
            var s=new Site(lot,facing);int dist=99;
            for(int k=1;k<=4;k++)for(int side=-2;side<=2;side++){
                var pos=s.at(side*16,-k*16,0);
                if(roads.road(pos.getX()>>4,pos.getZ()>>4))dist=Math.min(dist,k+Math.abs(side));
            }
            if(dist==99)continue;
            var probe=s.at(0,7,0);double r=forest.shape(probe.getX(),probe.getZ());
            long rank=dist*10000L+Math.round(Math.abs(r-1.04)*1600)
                +Math.floorMod(((long)lot.x*7349+lot.z)*31+facing.ordinal(),43);
            if(rank<bestRank){best=s;bestRank=rank;}
        }
        return best;
    }
    static CityFirstGenerator.ForestryPins pins(Site s,int y){
        return new CityFirstGenerator.ForestryPins(s.at(0,1,y+1),s.at(3,7,y+2),s.at(4,12,y+1),s.at(-4,4,y+1),s.out);
    }
    static void build(ChunkAccess c,Site s,int y){
        var cp=c.getPos();if(!cp.equals(s.lot))return;
        Direction along=s.out.getOpposite(),right=s.out.getClockWise();
        for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++)for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++){
            if(!s.reserves(x,z))continue;
            int u=s.u(x,z),v=s.v(x,z),d=Math.abs(u);
            // Only the actual loading and production yard replaces the forest floor.
            for(int h=1;h<=8;h++)put(c,x,y+h,z,Blocks.AIR);
            boolean main=v>=4&&v<=10&&d<=5,stock=v>=11&&v<=13&&u>=2&&u<=5;
            if(d<=1||main||stock||v>=2&&v<=5&&d<=5)
                put(c,x,y,z,main?(d<=1?Blocks.COBBLESTONE:Blocks.SPRUCE_PLANKS):stock?Blocks.SPRUCE_PLANKS:
                    (Math.floorMod(2*u+v,4)==0?Blocks.GRAVEL:Blocks.COARSE_DIRT));
            if(v>=3&&v<=5&&(u==-4||u==-3)){
                put(c,x,y+1,z,log(Blocks.OAK_LOG,along));
                if(u==-4)put(c,x,y+2,z,log(Blocks.OAK_LOG,along));
            }
            if(main){
                if(d==5&&(v==4||v==7||v==10)){
                    put(c,x,y,z,Blocks.STONE_BRICKS);
                    for(int h=1;h<=4;h++)put(c,x,y+h,z,Blocks.STRIPPED_SPRUCE_WOOD);
                }
                if(v==4||v==7||v==10||d==5)put(c,x,y+5,z,log(Blocks.STRIPPED_SPRUCE_LOG,d==5?along:right));
                if(d==4&&(v==4||v==10))put(c,x,y+4,z,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,u<0?right:right.getOpposite()));
                int h=6+(5-d)/2;
                if(v==4||v==10)for(int i=6;i<h;i++)
                    put(c,x,y+i,z,i==6?Blocks.STRIPPED_SPRUCE_WOOD:(d==0?Blocks.STRIPPED_SPRUCE_WOOD:Blocks.SPRUCE_PLANKS));
                if(d==0)put(c,x,y+h,z,Blocks.DARK_OAK_PLANKS);
                else put(c,x,y+h,z,Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,u<0?right:right.getOpposite()));
                if(v==7&&d==3)put(c,x,y+4,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
                if(u==3&&v==7){put(c,x,y+1,z,Blocks.SPRUCE_PLANKS);put(c,x,y+2,z,Blocks.STONECUTTER.defaultBlockState().setValue(StonecutterBlock.FACING,s.out));}
                if(u==4&&v==8)put(c,x,y+1,z,Blocks.CRAFTING_TABLE);
                if(u==-4&&v>=7&&v<=9)put(c,x,y+1,z,log(Blocks.SPRUCE_LOG,along));
            }
            if(stock){
                boolean post=(u==2||u==5)&&(v==11||v==13);
                if(post)for(int h=1;h<=3;h++)put(c,x,y+h,z,Blocks.STRIPPED_SPRUCE_WOOD);
                put(c,x,y+4,z,Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
                if(v==12&&u==4){
                    put(c,x,y+1,z,Blocks.BARREL);
                    var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",x);n.putInt("y",y+1);n.putInt("z",z);c.setBlockEntityNbt(n);
                }
                if(v==12&&u==5){put(c,x,y+1,z,Blocks.SPRUCE_PLANKS);put(c,x,y+2,z,Blocks.SPRUCE_SLAB);}
            }
        }
    }
    private static BlockState log(Block b,Direction d){return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS,d.getAxis());}
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState b){c.setBlockState(new BlockPos(x,y,z),b,false);}
}

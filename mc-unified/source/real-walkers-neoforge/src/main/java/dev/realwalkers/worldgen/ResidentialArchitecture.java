package dev.realwalkers.worldgen;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Street-facing masonry, usable entry and beds, and low roofs derived from the approved lane house. */
final class ResidentialArchitecture {
    static final int REVISION=27;
    private static final Direction N=Direction.NORTH,S=Direction.SOUTH;
    private final ChunkAccess c;
    private final int y;
    private final Rotation turn;
    private final long pattern;
    private ResidentialArchitecture(ChunkAccess c,int y,Rotation turn,long pattern){
        this.c=c;this.y=y;this.turn=turn;this.pattern=pattern;
    }
    static Rotation facing(CityFirstLayout.Parcel p){
        return p.faceX()>0?Rotation.CLOCKWISE_90:p.faceX()<0?Rotation.COUNTERCLOCKWISE_90:
            p.faceZ()>0?Rotation.CLOCKWISE_180:Rotation.NONE;
    }
    static BlockPos world(int x,int y,int z,int u,int v,Rotation turn){
        return switch(turn){
            case CLOCKWISE_90 -> new BlockPos(x+15-v,y,z+u);
            case CLOCKWISE_180 -> new BlockPos(x+15-u,y,z+15-v);
            case COUNTERCLOCKWISE_90 -> new BlockPos(x+v,y,z+15-u);
            default -> new BlockPos(x+u,y,z+v);
        };
    }
    static List<BlockPos> beds(int x,int y,int z,CityFirstLayout.Parcel p,boolean paired){
        var r=facing(p);
        return paired?List.of(world(x,y+1,z,3,9,r),world(x,y+1,z,12,9,r)):
            List.of(world(x,y+1,z,8,10,r));
    }
    static void build(ChunkAccess c,int y,CityFirstLayout.Parcel p,long seed,boolean paired,boolean secure){
        var cp=c.getPos();
        var home=new ResidentialArchitecture(c,y,facing(p),ClaimCityLayout.style(seed,cp.x,cp.z,0));
        if(paired){
            home.row(0,3,home.pattern);
            home.row(8,12,ClaimCityLayout.mix(home.pattern));
        }else home.detached(secure);
    }
    private void detached(boolean secure){
        // Retain the approved massing and fixtures. Ground-floor resident address is compatible
        // with the current one-level bed census; the decorated loft is still accessible to players.
        ChunmingLaneHouse.build(BlockPos.ZERO,(q,state)->{
            if(state.is(Blocks.CRAFTING_TABLE))state=Blocks.BARREL.defaultBlockState();
            if(state.is(Blocks.GREEN_BED)&&q.getY()==5)state=Blocks.RED_CARPET.defaultBlockState();
            if(state.is(Blocks.PACKED_MUD)&&(pattern&3)==1)state=Blocks.MUD_BRICKS.defaultBlockState();
            set(q.getX(),q.getY(),q.getZ(),state);
        },secure);
        bed(8,10,(pattern&1)==0?Blocks.GREEN_BED:Blocks.BROWN_BED);
        porch(3,0);
    }
    private void row(int off,int door,long style){
        final int first=off,last=off+7, front=1, back=12;
        final boolean variant=(style&1)==0;
        final Block stone=variant?Blocks.TUFF_BRICKS:Blocks.STONE_BRICKS;
        final Block fill=variant?Blocks.CALCITE:Blocks.WHITE_TERRACOTTA;
        final Block stem=variant?Blocks.STRIPPED_SPRUCE_WOOD:Blocks.STRIPPED_DARK_OAK_WOOD;
        final Block tile=variant?Blocks.DEEPSLATE_TILE_STAIRS:Blocks.BRICK_STAIRS;
        final Block cap=variant?Blocks.DEEPSLATE_TILE_SLAB:Blocks.BRICK_SLAB;
        final int stair=off==0?first+1:last-1;
        final int chimney=off==0?last-1:first+1;
        for(int x=first;x<=last;x++)for(int v=front;v<=back;v++){
            boolean side=x==first||x==last, wall=side||v==front||v==back, entry=v==front&&x==door;
            set(x,0,v,wall?stone:Blocks.SPRUCE_PLANKS);
            if(!(x==stair&&v>=6&&v<=8))set(x,4,v,Blocks.SPRUCE_PLANKS);
            if(!wall)continue;
            for(int h=1;h<=8;h++){
                if(entry&&h<=2)continue;
                boolean face=v==front||v==back;
                boolean post=side&&(face||v==5||v==9);
                set(x,h,v,h==4||h==8||post?stem:h==1?stone:h<=3?Blocks.PACKED_MUD:fill);
            }
        }
        for(int z=0;z<=13;z++){
            int d=Math.min(z,13-z),h=8+(d+1)/2+(d==6?1:0);
            for(int x=first;x<=last;x++){
                if((x==first||x==last)&&z>=front&&z<=back)
                    for(int y=9;y<h;y++)set(x,y,z,fill);
                if(z==10&&x==chimney)continue;
                if(z==0||z==13)set(x,h,z,Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,z<7?S:N));
                else if(d%2==1&&d!=5)set(x,h,z,cap);
                else set(x,h,z,tile.defaultBlockState().setValue(StairBlock.FACING,z<7?S:N));
                if(d==6)set(x,h+1,z,cap);
            }
        }
        int glass=door+(off==0?2:-2); window(glass,2,front,stone);
        window(door,6,front,stone);window(door,6,back,stone);
        if(variant) for(int x=door-1;x<=door+1;x++){
            if(x==door)set(x,9,1,DenseTownFabric.pane(true));
            set(x,x==door?11:10,1,Blocks.BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,x<door?Direction.EAST:Direction.WEST));
        }
        var d=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,N);
        set(door,1,front,d);set(door,2,front,d.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        set(door,3,front,stem); porch(door,0);
        set(glass,1,0,Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF,Half.TOP));
        set(glass,2,0,variant?Blocks.POTTED_FERN:Blocks.POTTED_POPPY);
        set(door,3,0,Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
        set(glass,3,2,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        set(door+(off==0?2:-2),1,4,Blocks.BARREL);
        for(int a=1;a<=4;a++)set(stair,a,a+4,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,S));
        for(int z=6;z<=8;z++)set(stair+(off==0?1:-1),5,z,Blocks.SPRUCE_FENCE);
        for(int a=1;a<=13;a++)set(chimney,a,10,a<=1?stone:Blocks.BRICKS);
        set(chimney,14,10,Blocks.POLISHED_ANDESITE_SLAB);
        set(chimney,1,9,Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING,N));
        set(door,5,9,Blocks.BARREL);set(door,6,9,Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT,true));
        set(door+(off==0?1:-1),5,10,Blocks.BOOKSHELF);
        bed(door,9,variant?Blocks.GREEN_BED:Blocks.BROWN_BED);
    }
    private void porch(int x,int z){
        set(x,0,z,Blocks.POLISHED_ANDESITE);set(x-1,0,z,Blocks.COBBLESTONE);set(x+1,0,z,Blocks.COBBLESTONE);
    }
    private void window(int x,int y,int z,Block stone){
        set(x,y-1,z,stone);
        set(x,y,z,DenseTownFabric.pane(true));set(x,y+1,z,DenseTownFabric.pane(true));
    }
    private void bed(int x,int z,Block block){
        var b=block.defaultBlockState().setValue(BedBlock.FACING,S);
        set(x,1,z-1,b);set(x,1,z,b.setValue(BedBlock.PART,BedPart.HEAD));
    }
    private void set(int x,int h,int z,Block block){set(x,h,z,block.defaultBlockState());}
    private void set(int x,int h,int z,BlockState state){
        if(x<0||z<0||x>=16||z>=16)throw new IllegalStateException("Residential detail crossed a chunk edge");
        var cp=c.getPos();var p=world(cp.getMinBlockX(),y+h,cp.getMinBlockZ(),x,z,turn);
        var rotated=state.rotate(turn);c.setBlockState(p,rotated,false);
        if(rotated.hasBlockEntity()){
            var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",p.getX());n.putInt("y",p.getY());n.putInt("z",p.getZ());c.setBlockEntityNbt(n);
        }
    }
}

package dev.realwalkers.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;

/** A roofed stall street inside two rows of shops, with cart access around the backs. */
final class MarketQuarter {
    private MarketQuarter(){}
    static int units(CivicHallSite site){return (site.width()-15)/7;}
    static void build(ChunkAccess chunk,CivicHallSite site,int y,int palette){
        int width=site.width(),mid=width/2,port=site.port()*16+8,len=units(site)*7;
        var outward=switch(site.facing()){case 1->Direction.WEST;case 2->Direction.EAST;
            case 4->Direction.NORTH;default->Direction.SOUTH;};
        var axis=(site.facing()&12)!=0?Direction.EAST:Direction.SOUTH;
        var foundation=palette==1?Blocks.TUFF_BRICKS:palette==3?Blocks.DEEPSLATE_BRICKS:Blocks.STONE_BRICKS;
        var infill=palette==3?Blocks.POLISHED_TUFF:palette==2?Blocks.PACKED_MUD:Blocks.CALCITE;
        var roof=palette==1?Blocks.DEEPSLATE_TILE_STAIRS:palette==3?Blocks.BLACKSTONE_STAIRS:Blocks.BRICK_STAIRS;
        Block[] canvas=palette==3?new Block[]{Blocks.GRAY_WOOL,Blocks.PURPLE_WOOL,Blocks.LIGHT_GRAY_WOOL}:
            new Block[]{Blocks.RED_WOOL,Blocks.YELLOW_WOOL,Blocks.GREEN_WOOL,Blocks.BLUE_WOOL};
        var cp=chunk.getPos();
        for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++)for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++){
            int u=site.u(x,z),v=site.v(x,z),a=Math.abs(u-mid),edge=Math.min(u,width-1-u);
            int bay=(v-7)/7,p=(v-7)%7;
            boolean active=v>=7&&v<7+len;
            boolean shop=active&&edge>=6&&edge<=13;
            boolean stall=active&&site.size()>=3&&a>=6&&a<=(site.size()==3?9:10)&&bay<units(site)-1&&p>=1&&p<=5;
            if(site.size()==2&&v>=23&&v<=27&&a>=6&&a<=10){stall=true;p=v-22;bay=0;}
            int outerStall=site.size()==3?9:10;
            boolean entry=v<=6&&Math.abs(u-port)<=5;
            boolean cross=v>=3&&v<=6&&u>=2&&u<width-2;
            boolean court=v>=7+len&&v<=width-3&&u>=2&&u<width-2;
            boolean service=edge>=1&&edge<=5&&v>=3&&v<=width-3;
            boolean aisle=v>=5&&v<=width-3;
            if(!(entry||cross||court||service||aisle))continue;
            Block paving=service?Blocks.GRAVEL:a<=2?Blocks.ANDESITE:
                (Math.floorMod(x*11+z*13,9)==0?Blocks.CRACKED_STONE_BRICKS:foundation);
            put(chunk,x,y,z,paving);
            Direction inward=u<mid?axis:axis.getOpposite();
            if(shop){
                boolean side=p==0||p==6, front=edge==13,back=edge==6;
                boolean door=p==3&&(front||back);
                boolean beam=p==0||p==6||p==1||p==5;
                if(side||front||back)for(int h=1;h<=5;h++){
                    if(door&&h<=2)continue;
                    boolean openWindow=front&&(p==2||p==4)&&h>=2&&h<=3;
                    put(chunk,x,y+h,z,openWindow?Blocks.GLASS_PANE:beam?
                        Blocks.STRIPPED_DARK_OAK_WOOD:h==1||h==5?foundation:infill);
                }
                if(door){
                    var state=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,front?inward:inward.getOpposite());
                    put(chunk,x,y+1,z,state);
                    put(chunk,x,y+2,z,state.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
                }
                int rise=Math.min(edge-6,13-edge);
                if(side)for(int h=6;h<6+rise;h++)put(chunk,x,y+h,z,infill);
                int kind=Math.floorMod(bay+(u<mid?0:2)+palette,5);
                Block stairs=kind==2?Blocks.DARK_OAK_STAIRS:kind==4?Blocks.DEEPSLATE_TILE_STAIRS:roof;
                Block ridge=stairs==Blocks.DARK_OAK_STAIRS?Blocks.DARK_OAK_SLAB:
                    stairs==Blocks.DEEPSLATE_TILE_STAIRS||stairs==Blocks.BLACKSTONE_STAIRS?Blocks.DEEPSLATE_TILE_SLAB:Blocks.BRICK_SLAB;
                put(chunk,x,y+6+rise,z,edge==9||edge==10?ridge.defaultBlockState():
                    stairs.defaultBlockState().setValue(StairBlock.FACING,edge<=9?inward:inward.getOpposite()));
                if(edge==7&&(p==1||p==5))put(chunk,x,y+1,z,Blocks.BARREL);
                if(edge==11&&p==1)put(chunk,x,y+1,z,Blocks.DARK_OAK_SLAB);
                if(edge==11&&p==4)put(chunk,x,y+1,z,Blocks.CRAFTING_TABLE);
                continue;
            }
            if(stall){
                boolean end=p==1||p==5;
                if(end&&(a==6||a==outerStall))for(int h=1;h<=3;h++)put(chunk,x,y+h,z,Blocks.SPRUCE_FENCE);
                if(a==7&&p>=2&&p<=4)put(chunk,x,y+1,z,Blocks.SPRUCE_SLAB);
                if(a==9&&p==3)put(chunk,x,y+1,z,Blocks.BARREL);
                int col=Math.floorMod(bay+(u<mid?1:0)+palette,canvas.length);
                Block fabric=p%2==0?Blocks.WHITE_WOOL:canvas[col];
                put(chunk,x,y+4,z,fabric);
                if(a==8)put(chunk,x,y+5,z,fabric);
                continue;
            }
            if(active&&a==4&&p==3){
                put(chunk,x,y+1,z,Blocks.STONE_BRICK_WALL);
                put(chunk,x,y+2,z,Blocks.LANTERN);
            }
            if(court&&edge>=6&&edge<=10&&v>=width-6){
                if(v==width-5)put(chunk,x,y+1,z,Blocks.BARREL);
                if(v==width-4&&edge==6)put(chunk,x,y+1,z,Blocks.LANTERN);
            }
        }
    }
    private static void put(ChunkAccess c,int x,int y,int z,Block b){
        put(c,x,y,z,b.defaultBlockState());
        if(b==Blocks.BARREL){
            var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",x);n.putInt("y",y);n.putInt("z",z);c.setBlockEntityNbt(n);
        }
    }
    private static void put(ChunkAccess c,int x,int y,int z,BlockState s){c.setBlockState(new BlockPos(x,y,z),s,false);}
}

package dev.realwalkers.worldgen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Spring's inn: clear street reception and stair, public dining hall, independent rear goods court. */
final class TimberInn {
    static final int REBUILD_REVISION=37, REVISION=38;
    private static final int LEFT=3,RIGHT=27,FRONT=4,BACK=22,UPPER=6;
    private static final int[] ROWS={8,13,18}, TABLES={7,11,14};
    private static final Block STONE=Blocks.STONE_BRICKS, PANEL=Blocks.WHITE_TERRACOTTA,
        BEAM=Blocks.STRIPPED_SPRUCE_WOOD, ROOF=Blocks.DEEPSLATE_TILE_STAIRS;
    private TimberInn(){}
    private static BlockPos at(CivicHallSite s,int u,int v,int y){return new BlockPos(s.worldX(u,v),y,s.worldZ(u,v));}
    static CityFirstGenerator.InnSite pins(CivicHallSite s,int y){
        var tables=new ArrayList<CityFirstGenerator.InnTable>();
        for(int v:ROWS)for(int u:TABLES)
            tables.add(new CityFirstGenerator.InnTable(tables.size()+1,at(s,u,v,y+2),at(s,u,v-1,y+1),at(s,u-1,v,y+1)));
        return new CityFirstGenerator.InnSite(at(s,18,FRONT,y+1),at(s,22,8,y+2),
            at(s,26,18,y+1),at(s,26,19,y+1),at(s,25,19,y+1),
            at(s,12,11,y+1),at(s,19,26,y+1),at(s,23,15,y+2),
            List.of(at(s,6,7,y+7),at(s,6,20,y+7),at(s,25,7,y+7),at(s,25,20,y+7)),List.copyOf(tables));
    }
    static List<BlockPos> guestRoute(CivicHallSite s,int y,BlockPos bed){
        int u=s.u(bed.getX(),bed.getZ()),v=s.v(bed.getX(),bed.getZ());
        if(bed.getY()!=y+7||u!=6&&u!=25||v!=7&&v!=20)return List.of();
        int room=v==7?9:18, side=u==6?13:21, inside=u==6?11:23;
        return List.of(at(s,18,5,y+1),at(s,18,6,y+1),at(s,18,12,y+7),
            at(s,side,room,y+7),at(s,inside,room,y+7));
    }
    static void build(ChunkAccess c,CivicHallSite s,int y,boolean layoutContract){
        var cp=c.getPos();
        Direction out=Direction.fromDelta(s.dx(),0,s.dz()),in=out.getOpposite(),along=(s.facing()&12)!=0?Direction.EAST:Direction.SOUTH;
        int port=s.port()*16+8;
        for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++)for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++){
            int u=s.u(x,z),v=s.v(x,z);
            if(u<0||u>=32||v<0||v>=32)continue;
            boolean main=u>=LEFT&&u<=RIGHT&&v>=FRONT&&v<=BACK;
            boolean publicPath=v<FRONT&&(Math.abs(u-port)<=2||v>=1&&u>=Math.min(18,port)-2&&u<=Math.max(18,port)+2);
            boolean goods=(u>=28&&v>=12&&v<=29)||(v>=23&&v<=29&&u>=9&&u<=30);
            if(publicPath||goods)put(c,x,y,z,(3*u+v)%8==0?Blocks.ANDESITE:goods?Blocks.GRAVEL:Blocks.COBBLESTONE);
            // Street porch projects over the front door; side deck approaches a separate goods door.
            if(v>=2&&v<FRONT&&u>=15&&u<=21){
                put(c,x,y,z,STONE);
                if(v==2&&(u==15||u==21))for(int h=1;h<=4;h++)put(c,x,y+h,z,h==1?STONE:BEAM);
                put(c,x,y+5,z,BEAM);
                put(c,x,y+6,z,stair(ROOF,in));
                if(v==2&&(u==16||u==20))put(c,x,y+4,z,lantern());
            }
            // Quiet covered side service from the alley, rear stock and an accessible central yard.
            if(goods&&u>=23&&u<=28&&v>=24&&v<=28){
                put(c,x,y,z,Blocks.SPRUCE_PLANKS);
                if((u==23||u==28)&&(v==24||v==28)){
                    put(c,x,y,z,STONE);
                    for(int h=1;h<=3;h++)put(c,x,y+h,z,BEAM);
                }
                put(c,x,y+4,z,BEAM);
                put(c,x,y+5,z,stair(Blocks.SPRUCE_STAIRS,in));
                if(v==25&&(u==24||u==27))put(c,x,y+3,z,lantern());
                if(v==27&&u>=25&&u<=27)fixture(c,x,y+1,z,Blocks.BARREL.defaultBlockState());
            }
            if(goods&&u>=12&&u<=14&&v==27)put(c,x,y+1,z,stair(Blocks.SPRUCE_STAIRS,out));
            if(!main)continue;
            boolean face=v==FRONT||v==BACK,wall=face||u==LEFT||u==RIGHT;
            boolean guest=v==FRONT&&u==18, rear=v==BACK&&u==18, service=u==RIGHT&&v==(layoutContract?20:18);
            boolean door=guest||rear||service;
            boolean stairs=u>=17&&u<=18&&v>=7&&v<=12;
            int run=v-6;
            put(c,x,y,z,wall?STONE:u>=21&&v>=13?Blocks.SMOOTH_STONE:u==16||u==19?Blocks.DARK_OAK_PLANKS:Blocks.SPRUCE_PLANKS);
            if(!stairs||v==12)put(c,x,y+UPPER,z,wall?BEAM:Blocks.SPRUCE_PLANKS);
            if(stairs){
                if(run>1)put(c,x,y+run-1,z,Blocks.SPRUCE_PLANKS);
                put(c,x,y+run,z,run==UPPER?Blocks.SPRUCE_PLANKS.defaultBlockState():stair(Blocks.SPRUCE_STAIRS,in));
            }
            if(wall)for(int h=1;h<=11;h++){
                if(door&&h<=2)continue;
                int module=Math.floorMod(face?u-LEFT:v-FRONT,5);
                boolean pane=!door&&module>=2&&module<=3&&(h==3||h==4||h==8||h==9);
                boolean column=module==0||face&&(u==LEFT||u==RIGHT);
                Direction normal=face?out:along;
                if(pane)put(c,x,y+h,z,DenseTownFabric.pane(normal.getAxis()==Direction.Axis.Z));
                else put(c,x,y+h,z,h==1?STONE:h==2||h==7?Blocks.POLISHED_ANDESITE:
                    h==6||h==11||column?BEAM:h<=5?Blocks.BRICKS:PANEL);
            }
            if(door)door(c,x,y+1,z,guest?out:rear?in:along);
            if(u==21&&v>=13&&v<=21){
                boolean kitchenDoor=v==16||v==19;
                for(int h=1;h<=5;h++)if(!kitchenDoor||h>=3)
                    put(c,x,y+h,z,h==1?STONE:h==5||h==3?BEAM:PANEL);
                if(kitchenDoor)door(c,x,y+1,z,along);
            }
            // In the common room, the oven is in the kitchen rather than in the public hearth bay.
            if(u==5&&v>=13&&v<=16){
                if(v==13||v==16)for(int h=1;h<=4;h++)put(c,x,y+h,z,STONE);
                if(v==14||v==15){put(c,x,y,z,Blocks.POLISHED_ANDESITE);put(c,x,y+1,z,Blocks.LANTERN);}
                put(c,x,y+4,z,Blocks.BRICKS);
            }
            if(v==8&&u>=21&&u<=24){
                put(c,x,y+1,z,Blocks.DARK_OAK_PLANKS);
                if(u==22)fixture(c,x,y+2,z,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,out));
            }
            for(int vT:ROWS)for(int uT:TABLES){
                if(u==uT&&v==vT){
                    put(c,x,y+1,z,Blocks.DARK_OAK_PLANKS);
                    fixture(c,x,y+2,z,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,out));
                }
                if(u==uT-1&&v==vT)fixture(c,x,y+1,z,Blocks.BARREL.defaultBlockState());
                if(u==uT&&v==vT+1)put(c,x,y+1,z,stair(Blocks.SPRUCE_STAIRS,in));
            }
            if(u==26&&v==18)fixture(c,x,y+1,z,Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING,along.getOpposite()));
            if(u==26&&v==19)fixture(c,x,y+1,z,Blocks.BARREL.defaultBlockState());
            if(v==15&&u>=22&&u<=26){
                put(c,x,y+1,z,Blocks.POLISHED_ANDESITE);
                if(u==23)fixture(c,x,y+2,z,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,in));
            }
            if(u==23&&v==20)put(c,x,y+1,z,Blocks.CAULDRON);
            if(v==21&&u>=24&&u<=26)put(c,x,y+1,z,u==24?Blocks.CRAFTING_TABLE:Blocks.SPRUCE_PLANKS);
            // Two quiet rooms per wing; each opens onto the guest hall.
            if(!wall&&(u==12||u==22||v==14&&(u<12||u>22))){
                boolean room=(u==12||u==22)&&(v==9||v==18);
                for(int h=7;h<=10;h++)if(!room||h>=9)put(c,x,y+h,z,h==10||h==9&&room?BEAM:PANEL);
                if(room)door(c,x,y+7,z,u==12?along:along.getOpposite());
            }
            if((v==7||v==20)&&(u==6||u==7||u==24||u==25)){
                boolean head=u==6||u==25;
                var bed=Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING,u<12?along.getOpposite():along)
                    .setValue(BedBlock.PART,head?BedPart.HEAD:BedPart.FOOT);
                if(layoutContract)fixture(c,x,y+7,z,bed);
                else put(c,x,y+7,z,bed);
            }
            if((v==8||v==21)&&(u==5||u==26)){
                fixture(c,x,y+7,z,Blocks.BARREL.defaultBlockState());put(c,x,y+8,z,Blocks.LANTERN);
            }
            if((u==8||u==24)&&(v==10||v==17))put(c,x,y+7,z,stair(Blocks.DARK_OAK_STAIRS,out));
            if((u==9||u==23)&&(v==10||v==17))put(c,x,y+7,z,Blocks.SPRUCE_PLANKS);
            if((u==8||u==14||u==24)&&(v==6||v==11||v==16||v==20)&&!stairs&&(u<20||v<13)){
                put(c,x,y+5,z,BEAM);put(c,x,y+4,z,lantern());
            }
            // Main long ridge, inset street-facing cross gable, and a chimney grounded on the kitchen wall.
            int roof=12+Math.min(v-FRONT,BACK-v)*2/3;
            if(u==LEFT||u==RIGHT)for(int h=12;h<roof;h++)put(c,x,y+h,z,h==roof-1?BEAM:PANEL);
            put(c,x,y+roof,z,v==13?Blocks.DEEPSLATE_TILES.defaultBlockState():stair(ROOF,v<13?in:out));
            int span=Math.abs(u-9);
            if(span<=5&&v<=9){
                int top=18-span;
                if(top>roof){
                    for(int h=roof+1;h<top;h++)
                        put(c,x,y+h,z,v==FRONT&&u==9&&h>=14&&h<=15?DenseTownFabric.pane(out.getAxis()==Direction.Axis.Z):
                            (h==top-1||u==5||u==13?BEAM:PANEL).defaultBlockState());
                    put(c,x,y+top,z,span==0?Blocks.DEEPSLATE_TILES.defaultBlockState():stair(ROOF,u<9?along:along.getOpposite()));
                }
            }
            if(u==27&&(v==15||v==16))for(int h=3;h<=19;h++)
                put(c,x,y+h,z,h==19?Blocks.POLISHED_ANDESITE:h%5==0?STONE:Blocks.BRICKS);
        }
        if(layoutContract)InnWalkContract.check(c,s,y,pins(s,y));
    }
    private static BlockState lantern(){return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true);}
    private static BlockState stair(Block block,Direction d){return block.defaultBlockState().setValue(StairBlock.FACING,d);}
    private static void door(ChunkAccess c,int x,int y,int z,Direction d){
        var b=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,d);
        put(c,x,y,z,b);put(c,x,y+1,z,b.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
    }
    private static void fixture(ChunkAccess c,int x,int y,int z,BlockState s){
        put(c,x,y,z,s);var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",x);n.putInt("y",y);n.putInt("z",z);c.setBlockEntityNbt(n);
    }
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState s){c.setBlockState(new BlockPos(x,y,z),s,false);}
}

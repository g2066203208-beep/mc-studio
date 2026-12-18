package dev.realwalkers.worldgen;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.ChunkAccess;

/** One detached house per plot. Extra sleeping places belong to the same family, not to a public housing queue. */
final class FamilyHomestead {
    static final int REVISION=39;
    private static final int L=2,R=13,F=3,B=11,ENTRY=7;
    private static final int[] BEDS={6,10,12};
    private FamilyHomestead(){}
    static BlockPos primaryBed(int x,int y,int z,CityFirstLayout.Parcel parcel){
        return ResidentialArchitecture.world(x,y+1,z,BEDS[0],9,ResidentialArchitecture.facing(parcel));
    }
    static java.util.List<BlockPos> memberBeds(int x,int floor,int z,CityFirstLayout.Parcel plot){
        var rot=ResidentialArchitecture.facing(plot);
        return java.util.Arrays.stream(BEDS).mapToObj(u->ResidentialArchitecture.world(x,floor+1,z,u,9,rot)).toList();
    }
    static void build(ChunkAccess c,int floor,CityFirstLayout.Parcel plot,long seed){
        var cp=c.getPos();var rot=ResidentialArchitecture.facing(plot);
        var h=new Maker(c,cp.getMinBlockX(),floor,cp.getMinBlockZ(),rot,
            Math.floorMod(ClaimCityLayout.style(seed,cp.x,cp.z,0),3));
        h.build();h.check();
    }

    private record Maker(ChunkAccess c,int x,int y,int z,Rotation rot,int form){
        private BlockPos at(int u,int h,int v){return ResidentialArchitecture.world(x,y+h,z,u,v,rot);}
        private void put(int u,int h,int v,Block b){put(u,h,v,b.defaultBlockState());}
        private void put(int u,int h,int v,BlockState b){c.setBlockState(at(u,h,v),b.rotate(rot),false);}
        private void fixture(int u,int h,int v,BlockState b){
            put(u,h,v,b);var p=at(u,h,v);var n=new CompoundTag();
            n.putString("id","DUMMY");n.putInt("x",p.getX());n.putInt("y",p.getY());n.putInt("z",p.getZ());c.setBlockEntityNbt(n);
        }
        private void door(int u,int v,Direction d){
            var b=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,d);
            put(u,1,v,b);put(u,2,v,b.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        }
        private void bed(int u){
            var b=(u==BEDS[0]?Blocks.BROWN_BED:Blocks.GREEN_BED).defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH);
            fixture(u,1,9,b.setValue(BedBlock.PART,BedPart.HEAD));
            fixture(u,1,10,b.setValue(BedBlock.PART,BedPart.FOOT));
        }
        void build(){
            Block base=form==0?Blocks.MOSSY_COBBLESTONE:form==1?Blocks.TUFF_BRICKS:Blocks.STONE_BRICKS;
            Block lower=form==0?Blocks.PACKED_MUD:form==1?Blocks.MUD_BRICKS:Blocks.BRICKS;
            Block plaster=form==1?Blocks.LIGHT_GRAY_TERRACOTTA:Blocks.CALCITE;
            Block beam=form==2?Blocks.STRIPPED_DARK_OAK_WOOD:Blocks.STRIPPED_SPRUCE_WOOD;
            Block roof=form==0?Blocks.DEEPSLATE_TILE_STAIRS:form==1?Blocks.DARK_OAK_STAIRS:Blocks.BRICK_STAIRS;
            Block cap=form==0?Blocks.DEEPSLATE_TILES:form==1?Blocks.DARK_OAK_PLANKS:Blocks.BRICKS;
            for(int u=1;u<=14;u++)for(int v=2;v<=12;v++){
                boolean house=u>=L&&u<=R&&v>=F&&v<=B,side=u==L||u==R,ends=v==F||v==B;
                boolean front=v==F&&u==ENTRY,back=v==B&&u==8;
                if(house){
                    put(u,0,v,side||ends?base:u>=10&&v<=6?Blocks.SMOOTH_STONE:Blocks.SPRUCE_PLANKS);
                    if(side||ends)for(int h=1;h<=5;h++){
                        if((front||back)&&h<=2)continue;
                        boolean pier=side&&ends||(ends?(u-L)%4==0:(v-F)%4==0);
                        boolean light=!pier&&(ends&&(u==4||u==5||u==10||u==11)||side&&(v==5||v==9))&&(h==2||h==3);
                        if(light)put(u,h,v,DenseTownFabric.pane(ends));
                        else put(u,h,v,h==1?base:h==5||pier?beam:h<=2?lower:plaster);
                    }
                }
                // Three geometry families: front gable, long ridge, and hipped roof. Same plan anchors survive them all.
                int a=Math.min(u-1,14-u),b=Math.min(v-2,12-v);
                int roofY=6+(form==0?a:form==1?b:Math.min(a,b+1))*2/3;
                boolean cross=form==0||form==2&&a<=b+1;
                Direction pitch=cross?(u<=7?Direction.EAST:Direction.WEST):(v<=7?Direction.SOUTH:Direction.NORTH);
                if(house&&(side||ends))for(int h=6;h<roofY;h++)put(u,h,v,h==roofY-1?beam:plaster);
                if((cross&&(u==7||u==8)||!cross&&v==7)&&house)put(u,roofY,v,cap);
                else put(u,roofY,v,roof.defaultBlockState().setValue(StairBlock.FACING,pitch));
                if(!house&&u!=1&&u!=14&&(v==2||v==12)&&roofY>6)
                    for(int h=6;h<roofY;h++)put(u,h,v,beam);
            }
            door(ENTRY,F,Direction.NORTH);door(8,B,Direction.SOUTH);
            for(int u=5;u<=9;u++)for(int v=1;v<=2;v++){
                if(v==1&&(u==5||u==9))for(int h=1;h<=3;h++)put(u,h,v,h==1?base:beam);
                put(u,4,v,beam);put(u,5,v,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.SOUTH));
            }
            put(6,3,1,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            for(int u=6;u<=8;u++)for(int v=0;v<=2;v++)put(u,0,v,v==2?Blocks.SPRUCE_PLANKS:Blocks.COBBLESTONE);
            for(int u=7;u<=9;u++)for(int v=12;v<=14;v++)put(u,0,v,v==12?Blocks.SPRUCE_PLANKS:Blocks.COARSE_DIRT);
            // The family eats and cooks in one shared room. Both sleeping rooms open on the same hall.
            put(4,1,5,Blocks.DARK_OAK_PLANKS);put(5,1,5,Blocks.DARK_OAK_STAIRS);
            put(4,1,6,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.NORTH));
            fixture(11,1,5,Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING,Direction.WEST));
            put(12,1,5,Blocks.SPRUCE_PLANKS);fixture(12,1,6,Blocks.BARREL.defaultBlockState());
            for(int h=2;h<=11;h++)put(13,h,5,h==11?Blocks.POLISHED_ANDESITE:Blocks.BRICKS);
            for(int u:new int[]{3,5,6,9,10,12})for(int h=1;h<=4;h++)put(u,h,7,h==4?beam:plaster);
            door(4,7,Direction.NORTH);door(11,7,Direction.NORTH);
            for(int u:BEDS)bed(u);
            // Fixed crossbeam provides a real top attachment for indoor lanterns.
            for(int u=3;u<=12;u++)put(u,4,4,beam);
            for(int u:new int[]{4,10})put(u,3,4,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            fixture(3,1,10,Blocks.BARREL.defaultBlockState());
            if(form==0)put(12,1,13,Blocks.COMPOSTER);
            if(form==1){put(12,0,13,Blocks.FARMLAND);put(12,1,13,Blocks.CARROTS);}
            if(form==2){put(12,0,13,Blocks.SPRUCE_PLANKS);fixture(12,1,13,Blocks.BARREL.defaultBlockState());}
        }
        void check(){
            for(int v=0;v<=10;v++)for(int h=1;h<=2;h++){
                var pos=at(7,h,v);var b=c.getBlockState(pos);
                if(!b.isAir()&&!b.is(BlockTags.WOODEN_DOORS)&&!b.getCollisionShape(c,pos).isEmpty())fail("family-aisle",pos);
            }
            for(int u:BEDS){var pos=at(u,1,9);if(!(c.getBlockState(pos).getBlock() instanceof BedBlock)||c.getBlockEntityNbt(pos)==null)fail("family-bed",pos);}
        }
        private void fail(String code,BlockPos p){
            if(Boolean.getBoolean("godone.qa.strictArchitecture"))throw new IllegalStateException(code+"@"+p.toShortString());
            LogUtils.getLogger().warn("GODONE_ARCHITECTURE_CHECK {}@{}",code,p.toShortString());
        }
    }
}

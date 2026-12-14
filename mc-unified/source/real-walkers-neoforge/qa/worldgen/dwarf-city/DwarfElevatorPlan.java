package dev.aeroprobe;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class DwarfElevatorPlan {
    static final int X=-8564,Z=8880, LOW=237,HIGH=452, PULLEY=459;
    static final BlockPos DRIVE=new BlockPos(X+1,PULLEY,Z), HOIST=new BlockPos(X,PULLEY,Z),
        BASE=new BlockPos(X,LOW,Z), UPPER_CALL=new BlockPos(X+2,HIGH+1,Z);
    private static final BlockState AIR=Blocks.AIR.defaultBlockState(), DARK=Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
        RIB=Blocks.TUFF_BRICKS.defaultBlockState(), PAD=Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
        TIMBER=Blocks.SPRUCE_PLANKS.defaultBlockState(), WINDOW=Blocks.LIGHT_GRAY_STAINED_GLASS.defaultBlockState(),
        BAR=Blocks.IRON_BARS.defaultBlockState(), COPPER=Blocks.WAXED_CUT_COPPER.defaultBlockState();
    private final Map<BlockPos,BlockState> m=new LinkedHashMap<>();
    private void put(int x,int y,int z,BlockState s){m.put(new BlockPos(X+x,y,Z+z),s);}
    private static BlockState create(String name){
        var b=BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create",name));
        if(b==Blocks.AIR)throw new IllegalStateException("Missing Create block "+name);
        return b.defaultBlockState();
    }
    static Map<BlockPos,BlockState> build(){
        var p=new DwarfElevatorPlan();
        p.shaft(); p.lower(); p.upper(); p.machine();
        return p.m;
    }
    private void shaft(){
        for(int y=LOW-1;y<=PULLEY;y++)for(int x=-3;x<=6;x++)for(int z=-3;z<=3;z++){
            boolean edge=x==-3||x==6||Math.abs(z)==3;
            boolean door=(y>=LOW+1&&y<=LOW+4||y>=HIGH+1&&y<=HIGH+4)&&z==-3&&Math.abs(x)<=1;
            put(x,y,z,edge&&!door?(y%12==0?RIB:DARK):AIR);
            if(x==3&&Math.abs(z)<=2)put(x,y,z,y%10==0?RIB:DARK);
            if(x==5&&z==0)put(x,y,z,Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.WEST));
            if(x==-3&&z==0&&y%15==3)put(x,y,z,Blocks.SHROOMLIGHT.defaultBlockState());
        }
    }
    private void lower(){
        for(int x=-8;x<=23;x++)for(int z=-13;z<=-3;z++){
            put(x,LOW,z,z==-13||x%9==0?RIB:PAD);
            for(int y=LOW+1;y<=LOW+4;y++)put(x,y,z,AIR);
            if(z==-13||x==-8||x==23){if(x!=23)put(x,LOW+1,z,BAR);}
            if(x%8==0&&z==-10){put(x,LOW+4,z,DARK);put(x,LOW+3,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));}
        }
        for(int x=-3;x<=2;x++)for(int z=-3;z<=-2;z++)put(x,LOW,z,RIB);
    }
    private void upper(){
        for(int px:new int[]{-9,9})for(int pz:new int[]{-22,-9,7})
            for(int y=417;y<HIGH;y++)for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)
                if(pz!=-22||Math.abs(px)<=5)put(px+dx,y,pz+dz,y%7==0?RIB:DARK);
        for(int px:new int[]{-4,4})for(int y=418;y<HIGH;y++)put(px,y,-23,y%7==0?RIB:DARK);

        for(int x=-10;x<=10;x++)for(int z=-11;z<=9;z++){
            boolean edge=Math.abs(x)==10||z==-11||z==9;
            for(int y=HIGH;y<=HIGH+7;y++){
                if(Math.abs(x)<=3&&z>=-2&&z<=2&&y<=HIGH+4)continue;
                if(y==HIGH)put(x,y,z,edge?RIB:TIMBER);
                else if(y==HIGH+7)put(x,y,z,Math.abs(x)%4==0?COPPER:Blocks.WAXED_CUT_COPPER_SLAB.defaultBlockState());
                else if(edge){
                    boolean front=z==-11&&Math.abs(x)<=2&&y<=HIGH+4;
                    put(x,y,z,front?AIR:(y==HIGH+1||y==HIGH+6||x%5==0?RIB:WINDOW));
                }else if(y<=HIGH+5)put(x,y,z,AIR);
            }
            if(x%6==0&&z%7==0&&Math.abs(x)>2)put(x,HIGH+6,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        }
        for(int x=-3;x<=2;x++)for(int z=-3;z<=-2;z++)put(x,HIGH,z,RIB);
        // North deck is a prepared transfer point, not a declared operating ropeway.
        for(int z=-25;z<=-12;z++)for(int x=-5;x<=5;x++){
            put(x,HIGH,z,Math.abs(x)==5?RIB:TIMBER);
            for(int y=HIGH+1;y<=HIGH+4;y++)put(x,y,z,AIR);
            if(Math.abs(x)==5)put(x,HIGH+1,z,BAR);
            if(Math.abs(x)==5&&z%6==0){put(x,HIGH+2,z,RIB);put(x,HIGH+3,z,Blocks.LANTERN.defaultBlockState());}
        }
    }
    private void machine(){
        put(0,PULLEY,0,create("elevator_pulley").setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH));
        put(1,PULLEY,0,create("creative_motor").setValue(BlockStateProperties.FACING,Direction.WEST));
        var fixed=create("elevator_contact").setValue(BlockStateProperties.FACING,Direction.WEST);
        put(2,LOW+1,0,fixed);put(2,HIGH+1,0,fixed);
        put(2,LOW+1,-1,Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACING,Direction.NORTH));
        put(2,HIGH+1,-1,Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACING,Direction.NORTH));
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)put(x,LOW,z,TIMBER);
        put(1,LOW+1,0,create("redstone_contact").setValue(BlockStateProperties.FACING,Direction.EAST));
        put(-1,LOW+1,1,create("brown_seat"));
        put(-1,LOW+1,-1,BAR);put(1,LOW+1,1,BAR);
    }
}

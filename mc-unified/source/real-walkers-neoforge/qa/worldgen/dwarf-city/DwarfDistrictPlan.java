package dev.aeroprobe;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

final class DwarfDistrictPlan {
    static final int X=-8608, Z=8864, DECK=237;
    private static final BlockState AIR=Blocks.AIR.defaultBlockState();
    private static final BlockState BRICK=Blocks.DEEPSLATE_BRICKS.defaultBlockState();
    private static final BlockState TUFF=Blocks.TUFF_BRICKS.defaultBlockState();
    private static final BlockState STONE=Blocks.STONE_BRICKS.defaultBlockState();
    private static final BlockState DARK=Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState GOLD=Blocks.WAXED_WEATHERED_CUT_COPPER.defaultBlockState();
    private static final BlockState LIGHT=Blocks.OCHRE_FROGLIGHT.defaultBlockState();
    private final Map<BlockPos,BlockState> set=new LinkedHashMap<>();
    private void put(int x,int y,int z,BlockState s){set.put(new BlockPos(X+x,y,Z+z),s);}
    static Map<BlockPos,BlockState> build(){
        var p=new DwarfDistrictPlan();
        p.bridge();
        p.quarter();
        return p.set;
    }
    private void bridge(){
        var track=BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create","track"));
        if(track==Blocks.AIR)throw new IllegalStateException("Create track absent");
        var rail=track.getStateDefinition().getPossibleStates().stream()
            .filter(s->"zo".equals(((net.minecraft.util.StringRepresentable)s.getValues().entrySet().stream().filter(e->e.getKey().getName().equals("shape")).findFirst().orElseThrow().getValue()).getSerializedName()))
            .filter(s->s.getValues().entrySet().stream().noneMatch(e->(e.getKey().getName().equals("waterlogged")||e.getKey().getName().contains("entity"))&&Boolean.TRUE.equals(e.getValue())))
            .findFirst().orElseThrow();
        // Straight and level, with separately supported tracks; pass from rock into cavern and back into rock.
        for(int z=-130;z<=130;z++){
            boolean platform=Math.abs(z)>=88&&Math.abs(z)<=110;
            int edge=platform?9:6;
            for(int x=-edge;x<=edge;x++){
                put(x,DECK-1,z,Math.abs(x)==edge?TUFF:DARK);
                put(x,DECK,z,Math.abs(x)==edge?TUFF:STONE);
                if(Math.abs(z)>=88){
                    for(int y=DECK+1;y<=DECK+7;y++){
                        boolean lining=y==DECK+7||Math.abs(x)==edge;
                        boolean band=z%6==0;
                        put(x,y,z,lining?(band?TUFF:BRICK):AIR);
                    }
                    if(z%8==0)for(int a:new int[]{-4,4})put(a,DECK+7,z,LIGHT);
                }else if(Math.abs(x)==edge){
                    put(x,DECK+1,z,z%7==0?TUFF:Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState());
                    if(z%14==0)put(x,DECK+2,z,LIGHT);
                }
            }
            put(-3,DECK+1,z,rail);put(3,DECK+1,z,rail);
        }
        // Longitudinal masonry arches; stone mass is concentrated over the piers.
        for(int z=-96;z<=96;z++){
            int phase=Math.floorMod(z+12,24)-12;
            int crown=DECK-5-(int)Math.round(14*(1-Math.sqrt(Math.max(0,1-Math.pow(phase/12.0,2)))));
            for(int x=-5;x<=5;x++)for(int y=crown;y<=DECK-2;y++)
                put(x,y,z,(Math.abs(x)>=4||y==crown)?TUFF:BRICK);
            if(Math.abs(phase)>=10)for(int x=-5;x<=5;x++)for(int y=195;y<crown;y++){
                int width=y<199?5: Math.abs(phase)==12?4:3;
                if(Math.abs(x)<=width)put(x,y,z,(y==198||y==211||y==222)?TUFF:BRICK);
            }
        }
    }
    private void quarter(){
        // Street sits at the original cavern floor, no excavation toward the surface.
        for(int z=-64;z<=76;z++)for(int x=8;x<=43;x++){
            if(x>=22&&x<=34 || (z>=-13&&z<=17) || z%28<4&&z%28>-4){
                put(x,195,z,(x==22||x==34||z==-13||z==17)?TUFF:(x+z)%7==0?STONE:DARK);
            }
        }
        for(int z=-51;z<=66;z+=19){
            for(int x:new int[]{12,39}){
                if(z>=-13&&z<=17&&x==12)continue;
                house(x,z,(z+51)/19,x>30);
            }
        }
        for(int z=-58;z<=72;z+=13){
            for(int x:new int[]{22,34}){
                for(int y=196;y<=199;y++)put(x,y,z,TUFF);
                put(x,200,z,LIGHT); put(x,201,z,DARK);
            }
        }
        for(int z=-9;z<=13;z+=11)for(int x=10;x<=18;x++){
            put(x,196,z,TUFF);put(x,197,z,Blocks.CAMPFIRE.defaultBlockState());
        }
        // Stair towers start at street level. Opposite flights run around the stone core.
        for(int z0:new int[]{-78,78}){
            for(int z=z0-6;z<=z0+6;z++)for(int x=7;x<=19;x++)for(int y=195;y<=237;y++){
                boolean border=x==7||x==19||z==z0-6||z==z0+6;
                boolean opening=(y>=196&&y<=199&&x==19&&Math.abs(z-z0)<=1)||
                    (y>=233&&y<=236&&x==7&&Math.abs(z-z0)<=2);
                if(border&&!opening&&(y%9!=0||(z==z0-6&&x%3==0)))put(x,y,z,y%7==0?TUFF:BRICK);
                if(y==195&&(x>7&&x<19&&Math.abs(z-z0)<6))put(x,y,z,STONE);
            }
            // Usable one-block rises along a wide switchback, with level landings.
            for(int k=0;k<42;k++){
                int d=k%14, y=196+k;
                int z=z0+(d<7?d-3:10-d);
                int x0=d<7?9:15;
                BlockState stair=Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,d<7?Direction.SOUTH:Direction.NORTH);
                for(int x=x0;x<x0+3;x++)for(int a=0;a<2;a++)put(x,y-a,z,a==0?stair:DARK);
                if(d==6||d==13)for(int x=9;x<=17;x++)put(x,y,z,STONE);
            }
            for(int x=7;x<=13;x++)for(int z=z0-2;z<=z0+2;z++)put(x,237,z,TUFF);
        }
    }
    private void house(int x,int z,int style,boolean east){
        int span=east?10:7, depth=6, maxY=203+style%3;
        for(int xx=x-span;xx<=x+span;xx++)for(int zz=z-depth;zz<=z+depth;zz++){
            put(xx,195,zz,STONE);
            boolean border=Math.abs(xx-x)==span||Math.abs(zz-z)==depth;
            for(int y=196;y<=maxY;y++){
                if(!border)continue;
                boolean front=xx==(east?x-span:x+span);
                if(front&&(Math.abs(zz-z)<=1&&y<=199||Math.abs(zz-z)==4&&y>=199&&y<=201))continue;
                put(xx,y,zz,y==maxY||zz%4==0?TUFF:BRICK);
            }
            put(xx,maxY+1,zz,DARK);
            if(Math.abs(zz-z)<=depth-2)put(xx,maxY+2,zz,TUFF);
            if(Math.abs(zz-z)<=1)put(xx,maxY+3,zz,TUFF);
        }
        put(x,200,z,LIGHT);
        int fx=east?x-span-1:x+span+1;
        for(int dz:new int[]{-4,4}){put(fx,198,z+dz,TUFF);put(fx,199,z+dz,LIGHT);}
        for(int dz=-6;dz<=6;dz++)put(fx,203,z+dz,GOLD);
    }
}

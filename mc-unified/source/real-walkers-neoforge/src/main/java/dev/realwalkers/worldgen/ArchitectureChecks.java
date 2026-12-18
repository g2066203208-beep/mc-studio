package dev.realwalkers.worldgen;

import java.util.ArrayList;
import java.util.List;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Cheap chunk-local QA: inspect what was actually written. Cross-chunk checks run against the save. */
final class ArchitectureChecks {
    static final int REVISION=28;
    static final Rules SPRING=new Rules(48,2,1,10);
    record Rules(int searchHeight,int headroom,int minRiser,int reportLimit) {
        Rules {
            if(searchHeight<12||searchHeight>128||headroom<2||headroom>4||minRiser!=1||reportLimit<1)
                throw new IllegalArgumentException("Invalid architecture thresholds");
        }
    }
    private ArchitectureChecks(){}
    static void check(ChunkAccess c,int y,CityFirstLayout.Parcel lot,boolean pair){check(c,y,lot,pair,false);}
    static void check(ChunkAccess c,int y,CityFirstLayout.Parcel lot,boolean pair,boolean family){
        var use=lot.use();
        if(use==CityFirstLayout.Use.OUTSIDE||use==CityFirstLayout.Use.GARDEN||use==CityFirstLayout.Use.POND||
            use==CityFirstLayout.Use.WOODLAND)return;
        var issues=new ArrayList<String>();
        var cp=c.getPos();var p=new BlockPos.MutableBlockPos();
        for(int h=1;h<=SPRING.searchHeight&&issues.size()<SPRING.reportLimit;h++)
            for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ()&&issues.size()<SPRING.reportLimit;z++)
                for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX()&&issues.size()<SPRING.reportLimit;x++){
                    p.set(x,y+h,z);var s=c.getBlockState(p);
                    if(s.getBlock() instanceof LanternBlock){
                        var down=!s.getValue(LanternBlock.HANGING);
                        var base=down?p.below():p.above();
                        var face=down?Direction.UP:Direction.DOWN;
                        if(!c.getBlockState(base).isFaceSturdy(c,base,face,SupportType.CENTER)) issue(issues,"lantern-support",p);
                    }else if(s.getBlock() instanceof FlowerPotBlock){
                        var base=p.below();
                        if(!c.getBlockState(base).isFaceSturdy(c,base,Direction.UP))issue(issues,"pot-base",p);
                    }else if(s.is(Blocks.CHAIN)){
                        var anchor=p.above();
                        if(c.getBlockState(anchor).isAir())issue(issues,"chain-anchor",p);
                    }else if(s.getBlock() instanceof DoorBlock){
                        var half=s.getValue(DoorBlock.HALF);
                        var other=p.relative(half==DoubleBlockHalf.LOWER?Direction.UP:Direction.DOWN);
                        var t=c.getBlockState(other);
                        if(!t.is(s.getBlock())||t.getValue(DoorBlock.HALF)==half||
                            t.getValue(DoorBlock.FACING)!=s.getValue(DoorBlock.FACING))issue(issues,"door-half",p);
                    }else if(s.getBlock() instanceof BedBlock){
                        var toward=s.getValue(BedBlock.FACING);
                        var half=s.getValue(BedBlock.PART);
                        var q=p.relative(half==BedPart.HEAD?toward.getOpposite():toward);
                        if(q.getX()>>4==cp.x&&q.getZ()>>4==cp.z){
                            var t=c.getBlockState(q);
                            if(!t.is(s.getBlock())||t.getValue(BedBlock.PART)==half||t.getValue(BedBlock.FACING)!=toward)
                                issue(issues,"bed-half",p);
                        }
                    }
                }
        if(use==CityFirstLayout.Use.HOME&&!family){
            var r=ResidentialArchitecture.facing(lot);int x=cp.getMinBlockX(),z=cp.getMinBlockZ();
            for(var bed:ResidentialArchitecture.beds(x,y,z,lot,pair))
                if(!(c.getBlockState(bed).getBlock() instanceof BedBlock)||c.getBlockState(bed).getValue(BedBlock.PART)!=BedPart.HEAD)
                    issue(issues,"home-bed-pin",bed);
            for(int u:pair?new int[]{3,12}:new int[]{3})
                for(int v=0;v<=(pair?2:4);v++)clear(c,ResidentialArchitecture.world(x,y+1,z,u,v,r),issues);
            for(int u:pair?new int[]{1,14}:new int[]{2}){
                for(int a=1;a<=4;a++){
                    var tread=ResidentialArchitecture.world(x,y+a*SPRING.minRiser,z,u,a+4,r);
                    if(!(c.getBlockState(tread).getBlock() instanceof StairBlock))issue(issues,"home-stair",tread);
                    clear(c,tread.above(),issues);
                }
                clear(c,ResidentialArchitecture.world(x,y+5,z,u,9,r),issues);
            }
        }
        if(!issues.isEmpty()){
            String context="R"+REVISION+" "+use+" "+cp+" "+issues;
            if(Boolean.getBoolean("godone.qa.strictArchitecture"))throw new IllegalStateException(context);
            LogUtils.getLogger().warn("GODONE_ARCHITECTURE_CHECK {}",context);
        }
    }
    static void roofColumn(ChunkAccess c,BlockPos cap){
        // A dormer is a framed extrusion. Its own cap may not span open air before its framing.
        if(!c.getBlockState(cap.below()).isAir())return;
        if(Boolean.getBoolean("godone.qa.strictArchitecture"))throw new IllegalStateException("dormer-support@"+cap.toShortString());
        LogUtils.getLogger().warn("GODONE_ARCHITECTURE_CHECK dormer-support@{}",cap.toShortString());
    }
    private static void clear(ChunkAccess c,BlockPos start,List<String> issues){
        for(int n=0;n<SPRING.headroom;n++){
            var p=start.above(n);var s=c.getBlockState(p);
            if(!s.isAir()&&!s.is(BlockTags.WOODEN_DOORS)&&!s.getCollisionShape(c,p).isEmpty())issue(issues,"protected-headroom",p);
        }
    }
    private static void issue(List<String> found,String code,BlockPos p){
        if(found.size()<SPRING.reportLimit)found.add(code+"@"+p.toShortString());
    }
}

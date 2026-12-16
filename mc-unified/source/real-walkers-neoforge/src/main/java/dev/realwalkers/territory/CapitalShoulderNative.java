package dev.realwalkers.territory;

import java.util.*;
import java.util.function.BiPredicate;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import static dev.realwalkers.territory.CapitalShoulderInfill.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

public final class CapitalShoulderNative {
    private CapitalShoulderNative(){}
    public record Result(boolean applied,int blocks,String detail){}
    private record Edit(LevelChunk chunk,BlockPos pos,BlockState before,BlockState after){}
    private static Result reject(String reason){return new Result(false,0,reason);}
    public static Result apply(ServerLevel level,List<Shoulder> lots,List<Point> carriageTrace,List<Rect> facilities,
            Candidate selected,int gradeY,int carriageSetback,long seed,BiPredicate<Integer,Integer> interior){
        if(!level.getServer().isSameThread())return reject("requires server thread");
        var footprint=selected.footprint();
        var facing=Facing.valueOf(selected.front().name());
        var form=CapitalLaneHouseBlueprint.build(CapitalLaneHouseBlueprint.Kind.STREET_12X6,facing,seed);
        if(form.width()!=footprint.width()||form.depth()!=footprint.depth())return reject("incompatible footprint");
        int roof=gradeY+form.height()-1;
        if(gradeY<=level.getMinBuildHeight()||roof>=level.getMaxBuildHeight())return reject("outside height limits");
        var ground=new Ground(){
            private LevelChunk at(int x,int z){
                return interior.test(x,z)&&level.getWorldBorder().isWithinBounds(new BlockPos(x,gradeY,z))
                    ?level.getChunkSource().getChunkNow(x>>4,z>>4):null;
            }
            private boolean clear(LevelChunk c,int x,int z,int h){
                for(int y=gradeY+1;y<=h;y++)if(!c.getBlockState(new BlockPos(x,y,z)).isAir())return false;
                return true;
            }
            public boolean buildable(int x,int z){
                var c=at(x,z); if(c==null)return false;
                var pos=new BlockPos(x,gradeY,z);var below=pos.below();
                return paving(c.getBlockState(pos))&&(foundation(c.getBlockState(below))||c.getBlockState(below).is(Blocks.DIRT))
                    &&c.getBlockState(below).isFaceSturdy(level,below,Direction.UP)&&clear(c,x,z,roof);
            }
            public boolean pedestrian(int x,int z){
                var c=at(x,z);
                return c!=null&&paving(c.getBlockState(new BlockPos(x,gradeY,z)))&&clear(c,x,z,gradeY+3);
            }
        };
        // Repeat the exact selection against current state; scan output alone is not permission to write.
        if(candidates(lots,ground,carriageTrace,facilities,12,6,2,carriageSetback).stream().noneMatch(c->
               c.plot().equals(selected.plot())&&c.footprint().equals(selected.footprint())&&
               c.front()==selected.front()&&c.doorstep().equals(selected.doorstep())))
            return reject("live shoulder / carriage / public passage revalidation failed");
        for(var entrance:form.entrances()){
            var a=entrance.approach();
            int dx=(facing==Facing.EAST?1:facing==Facing.WEST?-1:0);
            int dz=(facing==Facing.SOUTH?1:facing==Facing.NORTH?-1:0);
            if(!ground.pedestrian(footprint.x()+a.x()+dx,footprint.z()+a.z()+dz))
                return reject("actual rotated doorstep blocked");
        }
        var edits=new ArrayList<Edit>();
        // One native footing course exactly below approved building footprint; no outside-column edits.
        for(int z=footprint.z();z<=footprint.south();z++)for(int x=footprint.x();x<=footprint.east();x++){
            var p=new BlockPos(x,gradeY-1,z);
            var c=level.getChunkSource().getChunkNow(x>>4,z>>4);
            if(c==null||c.getBlockEntity(p)!=null)return reject("unverified subgrade");
            var before=c.getBlockState(p);
            if(before.is(Blocks.DIRT))edits.add(new Edit(c,p,before,Blocks.STONE_BRICKS.defaultBlockState()));
            else if(!foundation(before))return reject("unsupported subgrade");
        }
        var states=new HashMap<String,BlockState>();
        try{
            var registry=level.registryAccess().lookupOrThrow(Registries.BLOCK);
            for(var cell:form.cells()){
                var p=cell.pos();int x=footprint.x()+p.x(),z=footprint.z()+p.z();
                if(!footprint.contains(x,z)||p.y()<0||p.y()>=form.height())return reject("blueprint out of bounds");
                var pos=new BlockPos(x,gradeY+p.y(),z);
                var chunk=level.getChunkSource().getChunkNow(x>>4,z>>4);
                if(chunk==null)return reject("target unloaded");
                var state=states.get(cell.blockState());
                if(state==null){
                    state=BlockStateParser.parseForBlock(registry,cell.blockState(),false).blockState();
                    states.put(cell.blockState(),state);
                }
                var before=chunk.getBlockState(pos);
                if(state.isAir()){if(!before.isAir())return reject("blueprint requests excavation");continue;}
                if(!before.equals(state))edits.add(new Edit(chunk,pos,before,state));
            }
        }catch(com.mojang.brigadier.exceptions.CommandSyntaxException ex){return reject("invalid blueprint: "+ex.getMessage());}
        if(edits.isEmpty())return reject("no writes planned");
        // Quiet chunk writes avoid neighbor-driven edits outside the checked footprint. Then notify clients.
        var done=new ArrayList<Edit>();
        try{
            for(var edit:edits){
                if(edit.chunk().getBlockState(edit.pos())!=edit.before())throw new IllegalStateException("concurrent block change");
                if(edit.chunk().setBlockState(edit.pos(),edit.after(),false)==null)
                    throw new IllegalStateException("placement rejected at "+edit.pos());
                done.add(edit);
            }
        }catch(RuntimeException ex){
            for(var edit:done.reversed())edit.chunk().setBlockState(edit.pos(),edit.before(),false);
            return reject(ex.getMessage());
        }
        for(var edit:done)level.sendBlockUpdated(edit.pos(),edit.before(),edit.after(),Block.UPDATE_CLIENTS);
        return new Result(true,done.size(),"placed verified street frontage");
    }
    private static boolean paving(BlockState s){
        return s.is(Blocks.STONE_BRICKS)||s.is(Blocks.CRACKED_STONE_BRICKS)||s.is(Blocks.POLISHED_ANDESITE)
                ||s.is(Blocks.ANDESITE)||s.is(Blocks.BRICKS)||s.is(Blocks.SMOOTH_STONE)||s.is(Blocks.COBBLESTONE);
    }
    private static boolean foundation(BlockState s){
        return paving(s)||s.is(Blocks.STONE)||s.is(Blocks.MOSSY_STONE_BRICKS)||s.is(Blocks.STONE_BRICKS);
    }
}

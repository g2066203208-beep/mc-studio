package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** One reversible construction transaction, without creating chunks or touching the existing stone route. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalStreetSample {
    private CapitalStreetSample(){}
    public record Result(int x,int y,int z,Direction facing,int changes){}
    private record Candidate(int x,int z,Direction facing,int rank){}
    private record Edit(BlockPos pos,BlockState before,BlockState after){}
    @SubscribeEvent public static void register(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal("godone_capital_build_sample").requires(s->s.hasPermission(2))
            .executes(c->{try {
                var r=build(c.getSource().getLevel());
                c.getSource().sendSuccess(()->Component.literal("商住街区样板座标: "+r.x+" "+r.y+" "+r.z+"，朝 "+r.facing+"；放置 "+r.changes+" 格。"),true);
                return 1;
            } catch(Exception e){
                c.getSource().sendFailure(Component.literal(e.getMessage()));return 0;
            }}));
    }
    public static Result build(ServerLevel level) throws Exception {
        if(!level.getServer().isSameThread())throw new IllegalStateException("必须在游戏主线程施工");
        var claims=TerritoryHundredRuntime.claims(level.getServer());
        var ward=CapitalWard.active(level);
        var network=TerritoryHundredRuntime.roadNetwork(level.getServer());
        if(ward==null||claims.isEmpty()||network.isEmpty())throw new IllegalStateException("原城领地或商路未读取");
        var city=claims.getFirst();
        var original=VillageCapitalWalls.plan(city,claims,network.get(),ward,level.getSeed());
        int y=ward.core()-1;
        var reserved=new HashSet<Long>();
        for(var p:original.blocks().keySet())reserved.add(key(p.getX()>>4,p.getZ()>>4));
        var candidates=new ArrayList<Candidate>();
        int cx=city.centerX()>>4,cz=city.centerZ()>>4;
        for(int x=cx-5;x<=cx+5;x++)for(int z=cz-5;z<=cz+5;z++){
            int rank=Math.abs(x-cx)+Math.abs(z-cz);
            if(rank<2||rank>7||reserved.contains(key(x,z))||level.getChunkSource().getChunkNow(x,z)==null)continue;
            if(!ward.contains(16*x+.5,y,16*z+.5)||!ward.contains(16*x+15.5,y,16*z+15.5))continue;
            for(Direction face:Direction.Plane.HORIZONTAL){
                int nx=x+face.getStepX(),nz=z+face.getStepZ();
                if(level.getChunkSource().getChunkNow(nx,nz)==null)continue;
                int centerPaving=0;
                for(int i=4;i<=11;i++)for(int j=4;j<=11;j++)
                    if(paved(level.getBlockState(new BlockPos(16*nx+i,y,16*nz+j))))centerPaving++;
                if(centerPaving>=24)candidates.add(new Candidate(x,z,face,rank));
            }
        }
        candidates.sort(Comparator.comparingInt(Candidate::rank).thenComparingInt(Candidate::x)
           .thenComparingInt(Candidate::z).thenComparingInt(c->c.facing.ordinal()));
        var states=new HashMap<String,BlockState>();
        for(var c:candidates){
            var solid=VillageCapitalBlueprints.build(VillageCapitalBlueprints.Type.SHOP,
                 VillageCapitalBlueprints.Facing.valueOf(c.facing.name()));
            var changes=new ArrayList<Edit>();
            int ox=16*c.x,oz=16*c.z;
            var chunk=level.getChunkSource().getChunkNow(c.x,c.z);
            if(!vacant(level,c,y,solid.height()))continue;
            for(var part:solid.cells()){
                var p=part.pos();var at=new BlockPos(ox+p.x(),y+p.y(),oz+p.z());
                if(!ward.contains(at.getX()+.5,at.getY()+.5,at.getZ()+.5)){changes.clear();break;}
                var state=states.get(part.blockState());
                if(state==null){
                    state=BlockStateParser.parseForBlock(level.registryAccess().lookupOrThrow(Registries.BLOCK),part.blockState(),false).blockState();
                    states.put(part.blockState(),state);
                }
                var before=chunk.getBlockState(at);
                if(!before.equals(state))changes.add(new Edit(at,before,state));
            }
            if(changes.isEmpty())continue;
            boolean access=true;
            for(var door:solid.entrances()){
                var a=door.approach();
                var seam=new BlockPos(ox+a.x(),y,oz+a.z()).relative(c.facing);
                if(!connectPath(level,c,seam)){access=false;break;}
            }
            if(!access||solid.entrances().isEmpty())continue;
            int applied=0;
            try {
                for(var e:changes){
                    if(!level.setBlock(e.pos,e.after,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))
                        throw new IllegalStateException("样板放置失败 "+e.pos);
                    applied++;
                }
                for(var e:changes)
                    if(!level.getBlockState(e.pos).equals(e.after))throw new IllegalStateException("样板方块核验失败 "+e.pos);
            } catch(Exception failure) {
                for(int i=applied-1;i>=0;i--){
                    var e=changes.get(i);
                    level.setBlock(e.pos,e.before,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                }
                throw failure;
            }
            return new Result(ox,y,oz,c.facing,changes.size());
        }
        throw new IllegalStateException("未找到能接上实际石路的已加载空区块；没有改存档。候选数 "+candidates.size());
    }
    private static long key(int x,int z){return ((long)x<<32)|(z&0xffffffffL);}
    private static boolean paved(BlockState s){
        return s.is(Blocks.STONE_BRICKS)||s.is(Blocks.POLISHED_ANDESITE)||s.is(Blocks.SMOOTH_STONE)||s.is(Blocks.COBBLESTONE);
    }
    private static boolean plain(BlockState s){
        return s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.COARSE_DIRT);
    }
    private static boolean vacant(ServerLevel l,Candidate c,int y,int h){
        var chunk=l.getChunkSource().getChunkNow(c.x,c.z);
        var p=new BlockPos.MutableBlockPos();
        for(int x=0;x<16;x++)for(int z=0;z<16;z++){
            p.set(16*c.x+x,y,16*c.z+z);
            if(!plain(chunk.getBlockState(p))||chunk.getBlockEntity(p)!=null)return false;
            for(int dy=1;dy<h;dy++){
                p.setY(y+dy);
                if(!chunk.getBlockState(p).isAir())return false;
            }
        }
        return l.getEntities((net.minecraft.world.entity.Entity)null,
            new net.minecraft.world.phys.AABB(16*c.x,y+1,16*c.z,16*c.x+16,y+h,16*c.z+16)).isEmpty();
    }
    private static boolean connectPath(ServerLevel l,Candidate c, BlockPos seam){
        int cx=c.x+c.facing.getStepX(),cz=c.z+c.facing.getStepZ();
        var chunk=l.getChunkSource().getChunkNow(cx,cz);
        var queue=new ArrayDeque<BlockPos>();var seen=new HashSet<BlockPos>();
        queue.add(seam);seen.add(seam);
        while(!queue.isEmpty()){
            var p=queue.removeFirst();
            var ground=chunk.getBlockState(p);
            if((!plain(ground)&&!paved(ground)&&!ground.is(Blocks.DIRT_PATH))
                ||!ground.getFluidState().isEmpty()||!l.getBlockState(p.above()).isAir()||!l.getBlockState(p.above(2)).isAir())continue;
            if(paved(ground)&&Math.abs(p.getX()-seam.getX())+Math.abs(p.getZ()-seam.getZ())<=8)return true;
            for(Direction d:Direction.Plane.HORIZONTAL){
                var a=p.relative(d);
                if(a.getX()>>4==cx&&a.getZ()>>4==cz&&seen.add(a))queue.add(a);
            }
        }
        return false;
    }
}

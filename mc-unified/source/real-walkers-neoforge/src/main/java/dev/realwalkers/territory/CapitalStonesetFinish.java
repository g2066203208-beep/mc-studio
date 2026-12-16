package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Grade-level stone around every ordinary occupied district edge, never on farm, garden or protected ground. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalStonesetFinish {
    private CapitalStonesetFinish(){}
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final TicketType<Long> TICKET=TicketType.create("godone_city_stone_finish",Long::compareTo);
    private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
    private static volatile Result report;
    public record Result(MinecraftServer server,int stone,int protectedParcels){}
    public static Result result(MinecraftServer s){var r=report;return r!=null&&r.server==s?r:null;}
    static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
    public static int begin(ServerLevel l){
        if(!l.getServer().isSameThread()||JOBS.containsKey(l.getServer()))return 0;
        var g=CapitalInteriorSurvey.geometry(l).orElseThrow();var d=CapitalConstruction.surveyData(l);var rows=d.recover(g,l.getSeed());
        if(!d.complete||rows.isEmpty())throw new IllegalStateException("No saved capital");
        var v1=CapitalInteriorSurvey.assemble(l,g,rows);
        var main=new HashSet<Cell>();v1.plan().gatePaths().values().forEach(main::addAll);
        var palace=CapitalOrganicStreets.selectPalace(rows,g.plaza(),main);
        var p=VillageCapitalInteriorPlan.plan(l.getSeed(),rows.values(),g.plaza(),v1.gates(),g.interior()::contains,palace);
        var sites=CapitalDistrictLayout.sites(p,rows,palace,l.getSeed());
        var occupied=new HashSet<Cell>();var protectedLots=new TreeSet<Cell>();
        Cell farm=null;
        for(var s:sites){
           occupied.addAll(s.parcels());
           if(s.place()==Place.FARM){farm=s.anchor();protectedLots.addAll(s.parcels());}
           if(s.place()==Place.BATH||s.place()==Place.PUBLIC_COURT)protectedLots.addAll(s.parcels());
        }
        for(var r:CapitalGardenCourts.plan(rows,p,occupied,g.plaza(),farm,l.getSeed()))protectedLots.add(r.land());
        for(var row:rows.values())if(row.use()==Use.PROTECTED)protectedLots.add(row.cell());
        var pending=new ArrayList<>(g.interior());pending.removeAll(protectedLots);
        pending.sort(Comparator.comparingInt((Cell c)->CapitalOrganicStreets.distance(c,g.plaza())).thenComparing(Cell::compareTo));
        JOBS.put(l.getServer(),new Job(l,g,pending,protectedLots.size()));
        LOG.info("GODONE_STONESET_BEGIN chunks={} savedGardenPlots={}",pending.size(),protectedLots);
        return pending.size();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var j=JOBS.get(e.getServer());if(j==null)return;
        try{if(j.tick()){j.drop();JOBS.remove(e.getServer());}}
        catch(Exception ex){j.drop();JOBS.remove(e.getServer());LOG.error("GODONE_STONESET_STOP",ex);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=JOBS.remove(e.getServer());if(j!=null)j.drop();}
    private static final class Job{
        final ServerLevel l;final CapitalInteriorSurvey.Geometry g;final List<Cell> targets;final int protectedLots;
        ChunkPos ticket;int i,count,wait;
        Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,List<Cell> c,int p){this.l=l;this.g=g;targets=c;protectedLots=p;}
        void drop(){if(ticket!=null){l.getChunkSource().removeRegionTicket(TICKET,ticket,0,ticket.toLong());ticket=null;}}
        boolean tick(){
            if(i==targets.size()){
                l.getServer().saveEverything(true,false,true);
                CapitalBuildPipeline.completed(l,CapitalBuildPipeline.Stage.STONE_THRESHOLDS);
                report=new Result(l.getServer(),count,protectedLots);
                LOG.info("GODONE_STONESET_SAVED stoneBlocks={} protectedParcels={}",count,protectedLots);
                return true;
            }
            var c=targets.get(i);
            if(ticket==null){ticket=new ChunkPos(c.x(),c.z());l.getChunkSource().addRegionTicket(TICKET,ticket,0,ticket.toLong());}
            var chunk=l.getChunkSource().getChunkNow(c.x(),c.z());if(chunk==null){
                if(++wait>600)throw new IllegalStateException("Saved city parcel did not load");
                return false;
            }
            wait=0;int y=g.ward().core()-1;
            for(int x=0;x<16;x++)for(int z=0;z<16;z++){
                var p=new BlockPos(c.x()*16+x,y,c.z()*16+z);
                var floor=chunk.getBlockState(p);
                if(!floor.is(Blocks.GRASS_BLOCK)&&!floor.is(Blocks.DIRT_PATH)&&!floor.is(Blocks.DIRT)&&
                   !floor.is(Blocks.COARSE_DIRT)&&!floor.is(Blocks.ROOTED_DIRT))continue;
                var at=p.above();var upper=chunk.getBlockState(at);
                if(!upper.isAir()&&!upper.is(Blocks.SHORT_GRASS)&&!upper.is(Blocks.FERN))continue;
                if(!g.ward().contains(p.getX()+.5,p.getY()+.5,p.getZ()+.5)||chunk.getBlockEntity(p)!=null)continue;
                if(!upper.isAir())l.setBlock(at,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                var state=stone(p,c);
                if(l.setBlock(p,state,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))count++;
            }
            i++;drop();return false;
        }
        BlockState stone(BlockPos p,Cell c){
            // Irregular historic stone lots still meet as one continuous, level walking surface.
            var v=Math.floorMod(p.getX()*23+p.getZ()*29,37);
            return (v==0?Blocks.COBBLESTONE:v==1?Blocks.CRACKED_STONE_BRICKS:Blocks.STONE_BRICKS).defaultBlockState();
        }
    }
}

package dev.realwalkers.city;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.nio.file.*;
import java.util.*;

/** Explicit native same-save route upgrade, with complete survey preceding all block modification. */
@EventBusSubscriber(modid="aeroprobe")
public final class FlatTradeRoad {
    private static final String REQUEST="build-flat-trade-road.request";
    private static final String PROP="godone.flatTradeRoad.dir";
    private static final TicketType<ChunkPos> HOLD=TicketType.create("godone_flat_trade_road",Comparator.comparingLong(ChunkPos::toLong));
    private static final int GATE=1975, HALF_WIDTH=6, CLEAR=5;
    private static final BlockState PAVING=Blocks.COARSE_DIRT.defaultBlockState();
    private static Job active;
    private record Work(ChunkPos chunk,List<TradePavingPlan.Paver> columns){}
    private record GateCell(BlockPos p,BlockState original,BlockState built){}
    private static class Job {
        MinecraftServer server;ServerLevel level;Path evidence,marker;int y,phase,index,writes,reads;long last;
        final List<Work> route;final List<BlockState> layers;final List<GateCell> gates;
        Job(MinecraftServer s,Path d) throws Exception {
            server=s;level=s.overworld(); evidence=d;var data=s.getWorldPath(LevelResource.ROOT).resolve("data");
            marker=data.resolve("godone-flat-trade-road-v1.tsv");
            var village=Files.readAllLines(data.resolve("godone-flat-villages-v1.tsv"));
            if(village.size()!=3||!village.get(1).startsWith("qicheng\t0\t2000\t-60\t0\t1975\t")||
                !village.get(2).startsWith("mechanical\t0\t-2000\t-60\t0\t-1975\t"))
                throw new IllegalStateException("Built gates do not match configured endpoints");
            layers=List.copyOf(((FlatLevelSource)level.getChunkSource().getGenerator()).settings().getLayers());
            y=level.getMinBuildHeight()+layers.size()-1;
            if(y!=-61||layers.size()!=4||!layers.getLast().is(Blocks.GRASS_BLOCK))
                throw new IllegalStateException("Not the approved native four-layer superflat");
            route=plan(y);gates=doors(y,layers.getLast());
        }
    }
    static int centerX(int z){return FlatTradeRoadGeometry.centerX(z);}
    static List<Work> plan(int y){
        Map<ChunkPos,List<TradePavingPlan.Paver>> grouped=new LinkedHashMap<>();
        var seen=new HashSet<RoadSurfacePlanner.Point>();
        // Row of gallery sculptures reaches exactly x=-6 for part of this aisle.
        // Keep its blocks while retaining full two-way width and both shoulders.
        var points=List.of(new RoadSurfacePlanner.Point(0,GATE-1),new RoadSurfacePlanner.Point(0,-65),
            new RoadSurfacePlanner.Point(1,-65),new RoadSurfacePlanner.Point(1,-153),
            new RoadSurfacePlanner.Point(0,-153),new RoadSurfacePlanner.Point(0,-GATE+1));
        for(var p:MapRoadEditorPlan.footprint(points,y,HALF_WIDTH,4096))
            if(!seen.add(p.point()))throw new IllegalStateException("Duplicated paving point");
            else grouped.computeIfAbsent(new ChunkPos(p.point().x()>>4,p.point().z()>>4),c->new ArrayList<>()).add(p);
        int simpleTotal=(2*GATE-1)*(2*HALF_WIDTH+1);
        if(seen.size()<simpleTotal||seen.size()>simpleTotal+64||grouped.size()!=496)
            throw new IllegalStateException("Interrupted or incorrect cross-chunk footprint");
        for(int z=-GATE+1;z<GATE;z++){
            int cx=centerX(z);
            for(int x=cx-HALF_WIDTH;x<=cx+HALF_WIDTH;x++)
                if(!seen.contains(new RoadSurfacePlanner.Point(x,z)))throw new IllegalStateException("Road seam missing at "+x+","+z);
        }
        return grouped.entrySet().stream().map(e->new Work(e.getKey(),List.copyOf(e.getValue()))).toList();
    }
    private static BlockState block(String id){
        var key=ResourceLocation.parse(id);
        if(!BuiltInRegistries.BLOCK.containsKey(key))throw new IllegalStateException("Missing required block "+id);
        return BuiltInRegistries.BLOCK.get(key).defaultBlockState();
    }
    private static List<GateCell> doors(int y,BlockState grass){
        var all=new ArrayList<GateCell>();var air=Blocks.AIR.defaultBlockState();
        for(int sign:new int[]{1,-1}){
            boolean machine=sign<0;int z=GATE*sign;
            var deck=machine?Blocks.STONE_BRICKS.defaultBlockState():Blocks.DIRT_PATH.defaultBlockState();
            var wall=machine?block("create:andesite_casing"):Blocks.COBBLESTONE_WALL.defaultBlockState();
            var post=machine?block("create:andesite_casing"):Blocks.STRIPPED_OAK_LOG.defaultBlockState();
            var beam=machine?block("create:brass_casing"):Blocks.SPRUCE_PLANKS.defaultBlockState();
            var crest=machine?block("create:gearbox"):Blocks.LANTERN.defaultBlockState();
            var fence=machine?Blocks.SPRUCE_FENCE_GATE.defaultBlockState():Blocks.OAK_FENCE_GATE.defaultBlockState();
            for(int x=-6;x<=6;x++){
                if(Math.abs(x)<=5)all.add(new GateCell(new BlockPos(x,y,z),Math.abs(x)<=2?deck:grass,deck));
                for(int k=1;k<=7;k++){
                    BlockState orig=air;
                    if(k==1)orig=Math.abs(x)<=2?fence:Math.abs(x)==3?post:wall;
                    if(k>=2&&k<=4&&Math.abs(x)==3)orig=post;
                    if(k==5&&Math.abs(x)<=3)orig=beam;
                    if(k==6&&x==0)orig=crest;
                    BlockState now=k==6?(x==0&&machine?crest:beam):k==7&&x==0&&!machine?crest:k<=5&&Math.abs(x)==6?post:air;
                    all.add(new GateCell(new BlockPos(x,y+k,z),orig,now));
                }
            }
            for(int in=1;in<=4;in++)for(int x=-5;x<=5;x++) {
                if(Math.abs(x)>6-in)continue;
                int zz=z+sign*in;
                all.add(new GateCell(new BlockPos(x,y,zz),Math.abs(x)<=2?deck:grass,deck));
                for(int h=1;h<=CLEAR;h++)all.add(new GateCell(new BlockPos(x,y+h,zz),air,air));
            }
        }
        return List.copyOf(all);
    }
    @SubscribeEvent public static void start(ServerStartedEvent e){
        var s=e.getServer();String raw=System.getProperty(PROP,"");
        if(!raw.matches("/tmp/[A-Za-z0-9._-]+")||s.isDedicatedServer()||!CityStartupAdapter.isCanonicalWorld(s)||
            !(s.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource))return;
        var evidence=Path.of(raw);
        if(!Files.isRegularFile(evidence.resolve(REQUEST),LinkOption.NOFOLLOW_LINKS))return;
        try{
            active=new Job(s,evidence);
            LogUtils.getLogger().info("GODONE_FLAT_TRADE_START width=13 clear_width=11 clear_height=5 y=-61 modules={}",active.route.size());
        }catch(Exception error){LogUtils.getLogger().warn("GODONE_FLAT_TRADE_REFUSED",error);}
    }
    private static LevelChunk load(Job j,ChunkPos c){
        var got=j.level.getChunkSource().getChunk(c.x,c.z,ChunkStatus.FULL,true);
        if(!(got instanceof LevelChunk a))throw new IllegalStateException("Cannot survey native FULL chunk "+c);
        return a;
    }
    private static boolean exact(BlockState old,BlockState expected){
        if(old.equals(expected))return true;
        if(!old.is(expected.getBlock()))return false;
        // Own generated posts/walls/fences can update visual connections and hinge state after placement.
        return expected.is(Blocks.OAK_FENCE_GATE)||expected.is(Blocks.SPRUCE_FENCE_GATE)||
            expected.is(Blocks.COBBLESTONE_WALL)||expected.is(Blocks.LANTERN);
    }
    private static void gatePass(Job j,boolean place,boolean finalCheck){
        Map<ChunkPos,List<GateCell>> pieces=new LinkedHashMap<>();
        for(var g:j.gates)pieces.computeIfAbsent(new ChunkPos(g.p),a->new ArrayList<>()).add(g);
        for(var e:pieces.entrySet()){
            var c=e.getKey();
            j.level.getChunkSource().addRegionTicket(HOLD,c,0,c);
            try {
                var own=load(j,c);
                for(var g:e.getValue()){
                    var current=own.getBlockState(g.p);
                    if((own.getBlockEntity(g.p)!=null&&(!g.original.equals(g.built)||!exact(current,g.built)))||(!exact(current,g.built)&&(finalCheck||!exact(current,g.original))))
                        throw new IllegalStateException("Existing/changed gate block "+current+" at "+g.p);
                    if(place&&!exact(current,g.built)){
                        if(!j.level.setBlock(g.p,g.built,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))
                            throw new IllegalStateException("Gate placement failed at "+g.p);
                        j.writes++;
                    }
                }
            }finally{j.level.getChunkSource().removeRegionTicket(HOLD,c,0,c);}
        }
    }
    private static void inspect(Job j,LevelChunk c,Work work,boolean justReadback){
        if(c.getAllStarts().values().stream().anyMatch(s->s.isValid())||!c.getAllReferences().isEmpty())
            throw new IllegalStateException("Native structure protection in "+work.chunk);
        int bottom=j.level.getMinBuildHeight();
        for(var p:work.columns){
            int x=p.point().x(),z=p.point().z();var ground=new BlockPos(x,j.y,z);
            var state=c.getBlockState(ground);
            if(!j.level.getWorldBorder().isWithinBounds(ground)||c.getBlockEntity(ground)!=null||
               (!state.equals(PAVING)&&(justReadback||!state.equals(j.layers.getLast()))))
                throw new IllegalStateException("Existing ground/route mismatch at "+ground+" "+state);
            for(int k=0;k<j.layers.size()-1;k++){
                var its=new BlockPos(x,bottom+k,z);
                if(!c.getBlockState(its).equals(j.layers.get(k))||c.getBlockEntity(its)!=null)
                    throw new IllegalStateException("Protected subgrade at "+its);
            }
            if(c.getHeight(Heightmap.Types.WORLD_SURFACE,x&15,z&15)>j.y)
                throw new IllegalStateException("Obstructed column at "+ground);
        }
    }
    private static void finish(Job j)throws Exception{
        gatePass(j,false,true);
        if(!j.server.saveEverything(false,true,true))throw new IllegalStateException("Save not acknowledged");
        String report="gate_distance\tintergate_surface_rows\twidth\tclear_width\tclear_height\tchunks\tverified\tplaced\n"+
            "3950\t3949\t13\t11\t5\t496\t"+j.reads+"\t"+j.writes+"\n";
        if(!Files.exists(j.marker))Files.writeString(j.marker,report,StandardOpenOption.CREATE_NEW);
        Files.writeString(j.evidence.resolve("flat-road-complete.tsv"),report,StandardOpenOption.CREATE_NEW);
        LogUtils.getLogger().info("GODONE_FLAT_TRADE_COMPLETE verified={} placed={} gates=2",j.reads,j.writes);
        active=null;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var j=active;
        if(j==null||e.getServer()!=j.server||j.server.getPlayerCount()!=1)return;
        try{
            if(j.index==0&&j.phase==0)gatePass(j,false,false);
            int budget=j.phase==1?1:2; // At most two route chunks; no world-wide residency.
            while(budget-->0&&j.index<j.route.size()){
                var w=j.route.get(j.index);var at=w.chunk;
                j.level.getChunkSource().addRegionTicket(HOLD,at,0,at);
                try{
                    var c=load(j,at);inspect(j,c,w,j.phase==2);
                    if(j.phase==1)for(var p:w.columns){
                        var b=new BlockPos(p.point().x(),j.y,p.point().z());
                        if(!c.getBlockState(b).equals(PAVING)){
                            if(!j.level.setBlock(b,PAVING,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))
                                throw new IllegalStateException("Road placement refused at "+b);
                            j.writes++;
                        }
                    }
                    if(j.phase==2)j.reads+=w.columns.size();
                }finally{j.level.getChunkSource().removeRegionTicket(HOLD,at,0,at);}
                j.index++;
                if(j.index%32==0)LogUtils.getLogger().info("GODONE_FLAT_TRADE_PROGRESS phase={} modules={}/{} writes={}",j.phase,j.index,j.route.size(),j.writes);
            }
            if(j.index<j.route.size())return;
            if(j.phase==0){
                LogUtils.getLogger().info("GODONE_FLAT_TRADE_SURVEY_PASSED columns="+j.route.stream().mapToInt(w->w.columns.size()).sum()+" modules=496 gate_preflight=true");
            }else if(j.phase==1){
                gatePass(j,false,false);
                gatePass(j,true,false);
            }else {finish(j);return;}
            j.phase++;j.index=0;
        }catch(Exception ex){
            LogUtils.getLogger().warn("GODONE_FLAT_TRADE_STOP phase="+j.phase+" index="+j.index+" writes="+j.writes,ex);
            try{Files.writeString(j.evidence.resolve("flat-road-stop.txt"),ex.toString());}catch(Exception ignored){}
            active=null;
        }
    }
    @SubscribeEvent public static void stopping(ServerStoppingEvent e){if(active!=null&&active.server==e.getServer())active=null;}
}

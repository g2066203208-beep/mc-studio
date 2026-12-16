package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Curved footprint, bounded asynchronous chunk tickets, durable block-backed completion. */
final class FactionRoadSurface {
    private static final net.minecraft.server.level.TicketType<Long> TICKET=net.minecraft.server.level.TicketType.create(
        "godone_curved_road_paving",Comparator.<Long>naturalOrder(),360);
    private final Map<Long,byte[]> masks=new HashMap<>();
    private final Map<FactionRoadGraph.Link,Set<Long>> lineChunks=new LinkedHashMap<>();
    private final Map<Long,Integer> waiting=new LinkedHashMap<>();
    private final Set<Long> blocked=new LinkedHashSet<>();
    private final Deque<Long> planQueue=new ArrayDeque<>();
    private final Set<Long> examined=new HashSet<>();
    private boolean initialized,reported,firstBendFinished;
    private int placed, checkpoint;
    FactionRoadSurface(FactionRoadGraph graph,List<TerritoryHundredPlan.Claim> claims){
        for(var link:graph.links()){
            var chunks=new LinkedHashSet<Long>();
            lineChunks.put(link,chunks);
            for(var m:FactionRoadAlignment.sample(link,claims)){
                int bonus=m.bend()?1:0, bound=FactionRoadGraph.OUTER_HALF_WIDTH+bonus+1;
                int left=(int)Math.floor(m.x()),north=(int)Math.floor(m.z());
                for(int x=left-bound;x<=left+bound;x++)for(int z=north-bound;z<=north+bound;z++){
                    double dx=x-m.x(),dz=z-m.z(),s=dx*dx+dz*dz;
                    if(s>(bound-.5)*(bound-.5))continue;
                    int lane=Math.max(0,(int)Math.floor(Math.sqrt(s)+.499)-bonus);
                    if(lane>FactionRoadGraph.OUTER_HALF_WIDTH)continue;
                    long key=ChunkPos.asLong(x>>4,z>>4);
                    var mask=masks.computeIfAbsent(key,ignored->{var a=new byte[256];Arrays.fill(a,(byte)127);return a;});
                    int pos=(x&15)+16*(z&15);
                    mask[pos]=(byte)Math.min(lane,mask[pos]);
                    if(lane<=FactionRoadGraph.HALF_WIDTH)chunks.add(key);
                }
            }
        }
    }
    static net.minecraft.world.level.block.state.BlockState block(FactionRoadMaterials.Tile t,boolean eastWest){
        var b=switch(t){
            case PACKED_MUD->Blocks.PACKED_MUD;case COARSE_DIRT->Blocks.COARSE_DIRT;case ROOTED_DIRT->Blocks.ROOTED_DIRT;
            case SAND->Blocks.SAND;case SANDSTONE->Blocks.SANDSTONE;case SMOOTH_SANDSTONE->Blocks.SMOOTH_SANDSTONE;
            case OAK_PLANKS->Blocks.OAK_PLANKS;case SPRUCE_PLANKS->Blocks.SPRUCE_PLANKS;case STRIPPED_SPRUCE->Blocks.STRIPPED_SPRUCE_LOG;
            case GRAVEL->Blocks.GRAVEL;case RED_BRICKS->Blocks.BRICKS;case GRANITE->Blocks.GRANITE;
            case STONE_BRICKS->Blocks.STONE_BRICKS;case ANDESITE->Blocks.ANDESITE;case COBBLESTONE->Blocks.COBBLESTONE;
        };
        return t==FactionRoadMaterials.Tile.STRIPPED_SPRUCE
            ? b.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,
                eastWest?net.minecraft.core.Direction.Axis.X:net.minecraft.core.Direction.Axis.Z)
            : b.defaultBlockState();
    }
    void tick(ServerLevel l){
        refreshFirstBend(l);
        if(Boolean.getBoolean("godone.curvedRoads.buildAll")){batch(l);return;}
        var data=FactionRoadConstructionData.get(l);
        for(var p:l.players()){
            var here=p.chunkPosition();
            for(int r=0;r<=4;r++)for(int dz=-r;dz<=r;dz++)for(int dx=-r;dx<=r;dx++){
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
                long key=ChunkPos.asLong(here.x+dx,here.z+dz);
                if(data.done.contains(key)||!masks.containsKey(key)||examined.contains(key))continue;
                if(l.getChunkSource().getChunkNow(here.x+dx,here.z+dz)==null)continue;
                examined.add(key);
                if(pave(l,key))data.complete(key);
                return;
            }
        }
    }
    private void batch(ServerLevel l){
        var data=FactionRoadConstructionData.get(l);
        var server=l.getServer();var source=l.getChunkSource();int now=server.getTickCount();
        if(!initialized){
            var target=new LinkedHashSet<Long>();
            for(var line:lineChunks.values())target.addAll(line);
            for(long k:target)if(!data.done.contains(k))planQueue.add(k);
            initialized=true;checkpoint=data.done.size();
            log("GODONE_CURVED_ROADS_START chunks="+target.size()+" resumed="+checkpoint+" links="+lineChunks.size());
        }
        if(reported)return;
        int budget=6;
        for(var it=waiting.entrySet().iterator();it.hasNext();){
            var e=it.next();long k=e.getKey();var cp=new ChunkPos(k);
            if(source.getChunkNow(cp.x,cp.z)!=null&&budget>0){
                if(pave(l,k))data.complete(k);else blocked.add(k);
                budget--;source.removeRegionTicket(TICKET,cp,0,k);it.remove();
            }else if(now-e.getValue()>310){
                blocked.add(k);source.removeRegionTicket(TICKET,cp,0,k);it.remove();
            }
        }
        if(data.done.size()-checkpoint>=128){
            checkpoint=data.done.size();
            log("GODONE_CURVED_ROADS_PROGRESS chunks="+checkpoint+" open="+planQueue.size()+" active="+waiting.size()+" blocked="+blocked.size()+" placed="+placed);
        }
        if(now%2==0&&server.getCurrentSmoothedTickTime()<58){
            for(int i=0;i<7&&waiting.size()<24&&!planQueue.isEmpty();i++){
                long key=planQueue.removeFirst();
                if(data.done.contains(key))continue;
                var cp=new ChunkPos(key);waiting.put(key,now);source.addRegionTicket(TICKET,cp,0,key);
            }
        }
        if(waiting.isEmpty()&&planQueue.isEmpty()){
            var graph=new HashMap<String,List<String>>();
            int complete=0;
            for(var e:lineChunks.entrySet()){
                var a=e.getKey().from();var b=e.getKey().to();
                graph.computeIfAbsent(a,k->new ArrayList<>());graph.computeIfAbsent(b,k->new ArrayList<>());
                if(!data.done.containsAll(e.getValue()))continue;
                graph.get(a).add(b);graph.get(b).add(a);complete++;
            }
            var visited=new HashSet<String>();var q=new ArrayDeque<String>();q.add("realm_001");visited.add("realm_001");
            while(!q.isEmpty())for(var v:graph.getOrDefault(q.remove(),List.of()))if(visited.add(v))q.add(v);
            // Position blocks and completion ledger are flushed together before any success marker.
            server.saveEverything(true,false,true);
            log("GODONE_CURVED_ROADS_SAVED chunks="+data.done.size()+" links="+complete+"/"+lineChunks.size()+
                    " citiesReachable="+visited.size()+" blocked="+blocked.size()+" sampleBlocked="+blocked.stream().limit(6).map(ChunkPos::new).toList());
            reported=true;
        }
    }
    void release(ServerLevel l){
        for(long key:waiting.keySet())l.getChunkSource().removeRegionTicket(TICKET,new ChunkPos(key),0,key);
        waiting.clear();
    }
    private boolean pave(ServerLevel l,long key){
        var cp=new ChunkPos(key);var mask=masks.get(key);if(mask==null)return false;
        var c=l.getChunkSource().getChunkNow(cp.x,cp.z);if(c==null)return false;
        boolean allCore=true;
        for(int i=0;i<256;i++){
            int lane=mask[i];if(lane>FactionRoadGraph.OUTER_HALF_WIDTH)continue;
            var p=new BlockPos(cp.getMinBlockX()+(i&15),64,cp.getMinBlockZ()+(i>>4));
            var floor=l.getBlockState(p);
            boolean clear=l.getBlockState(p.above()).isAir()&&l.getBlockState(p.above(2)).isAir()&&l.getBlockState(p.above(3)).isAir();
            if(!clear){if(lane<=5)allCore=false;continue;}
            var tile=FactionRoadMaterials.naturalPlains(p.getX(),p.getZ(),p.getX(),lane,l.getSeed());
            if(floor.is(Blocks.GRASS_BLOCK)&&tile!=null){
                boolean wrote=l.setBlock(p,block(tile,true),2);
                if(wrote)placed++;else if(lane<=5)allCore=false;
            } else if(lane<=5&&!alreadyRoad(floor)){
                allCore=false;
            }
        }
        return allCore;
    }
    /**
     * Finish the 001–002 trial bend without touching city approaches. Reuse the
     * built road mask; only the known old trial-strip palette is replaceable
     * inside its surveyed bounds. Other stone and all above-road blocks stay put.
     */
    private void refreshFirstBend(ServerLevel level){
        if(firstBendFinished || level.getServer().getTickCount()%20!=0)return;
        for(int cx=832>>4;cx<=946>>4;cx++)for(int cz=617>>4;cz<=662>>4;cz++)
            if(level.getChunkSource().getChunkNow(cx,cz)==null)return;
        firstBendFinished=true;
        int legacy=0,styled=0;
        for(int z=617;z<=662;z++)for(int x=832;x<=946;x++){
            var mask=masks.get(ChunkPos.asLong(x>>4,z>>4));
            if(mask==null)continue;
            int lane=mask[(x&15)+16*(z&15)];
            if(lane>FactionRoadGraph.OUTER_HALF_WIDTH)continue;
            var p=new BlockPos(x,64,z);var current=level.getBlockState(p);
            if(!level.getBlockState(p.above()).isAir()||!level.getBlockState(p.above(2)).isAir()||
               !level.getBlockState(p.above(3)).isAir())continue;
            boolean oldStrip=x<=895&&z>=629&&z<=635&&
                (current.is(Blocks.STONE_BRICKS)||current.is(Blocks.ANDESITE)||current.is(Blocks.COBBLESTONE));
            if(!oldStrip&&!current.is(Blocks.PACKED_MUD)&&!current.is(Blocks.COARSE_DIRT)&&!current.is(Blocks.ROOTED_DIRT))continue;
            if(lane<=FactionRoadGraph.HALF_WIDTH&&!oldStrip) {
                // Taper the treatment into the already paved earth road at either end.
                double blend=Math.min(Math.min((x-832)/10.0,(662-z)/10.0),1.0);
                if(FactionRoadMaterials.blendNoise(x,z,4,level.getSeed()^116L)>blend)continue;
            }
            double edge=FactionRoadMaterials.blendNoise(x,z,10,level.getSeed()^201L);
            var next=(lane>=5&&edge>.43?Blocks.COARSE_DIRT:Blocks.PACKED_MUD).defaultBlockState();
            if(!current.equals(next)&&level.setBlock(p,next,2)){
                styled++;
                if(oldStrip)legacy++;
            }
        }
        if(styled>0)level.getServer().saveEverything(true,false,true);
        log("GODONE_FIRST_BEND_FINISHED legacy="+legacy+" styled="+styled);
    }
    private static boolean alreadyRoad(net.minecraft.world.level.block.state.BlockState s){
        return s.is(Blocks.DIRT_PATH)||s.is(Blocks.PACKED_MUD)||s.is(Blocks.COARSE_DIRT)||s.is(Blocks.ROOTED_DIRT)
               ||s.is(Blocks.SAND)||s.is(Blocks.SANDSTONE)||s.is(Blocks.SMOOTH_SANDSTONE)||s.is(Blocks.GRAVEL)
               ||s.is(Blocks.OAK_PLANKS)||s.is(Blocks.SPRUCE_PLANKS)||s.is(Blocks.STRIPPED_SPRUCE_LOG)
               ||s.is(Blocks.STONE_BRICKS)||s.is(Blocks.ANDESITE)||s.is(Blocks.COBBLESTONE)
               ||s.is(Blocks.BRICKS)||s.is(Blocks.GRANITE);
    }
    private static void log(String line){com.mojang.logging.LogUtils.getLogger().info(line);}
}

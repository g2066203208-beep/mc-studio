package dev.realwalkers.worldgen;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class CityMenuCapture {
    static List<ChunkPos> plan,centers;
    static final Set<ChunkPos> scanned=new HashSet<>();
    static int frame,stage=-1,start,slabs,fixtures,noContact,seams;
    static boolean finished;
    static void audit(ServerLevel l,ChunkPos p){
        var c=l.getChunkSource().getChunkNow(p.x,p.z);
        if(c==null||!l.hasChunk(p.x+1,p.z)||!l.hasChunk(p.x-1,p.z)||!l.hasChunk(p.x,p.z+1)||!l.hasChunk(p.x,p.z-1))return;
        if(!scanned.add(p))return;
        var parts=c.getSections();var cell=new BlockPos.MutableBlockPos();
        for(int i=0;i<parts.length;i++){
            if(!parts[i].maybeHas(s->s.getBlock() instanceof SlabBlock))continue;
            var y0=c.getSectionYFromSectionIndex(i)*16;
            for(int y=0;y<16;y++)for(int x=0;x<16;x++)for(int z=0;z<16;z++){
                if(!(parts[i].getBlockState(x,y,z).getBlock() instanceof SlabBlock))continue;
                slabs++;
                cell.set(p.getMinBlockX()+x,y0+y,p.getMinBlockZ()+z);
                for(var issue:BuildingSlabAudit.inspect(l,cell)){
                    switch(issue){
                        case FIXTURE_GAP->{ fixtures++;System.out.println("GODONE_SLAB_TOWN_FIXTURE "+cell.toShortString()+" "+l.getBlockState(cell));}
                        case FLOATING->{ noContact++;if(noContact<=40)System.out.println("GODONE_SLAB_TOWN_FLOAT "+cell.toShortString()+" "+l.getBlockState(cell));}
                        case SEAM->seams++;
                    }
                }
            }
        }
    }
    @SubscribeEvent static void step(ClientTickEvent.Post e){
        var m=Minecraft.getInstance();var s=m.getSingleplayerServer();
        if(finished||s==null||m.player==null||m.screen!=null||m.getOverlay()!=null||++frame%10!=0)return;
        var playerId=m.player.getUUID();
        s.execute(()->{
            if(finished)return;
            var l=s.overworld();var p=s.getPlayerList().getPlayer(playerId);
            if(p==null)return;
            if(plan==null){
                if(!(l.getChunkSource().getGenerator() instanceof CityFirstGenerator g))throw new IllegalStateException("same generated city save required");
                plan=g.primaryBuildChunks(l.getSeed());
                var cells=new TreeMap<String,ChunkPos>();
                for(var c:plan){
                    int x=Math.floorDiv(c.x,7)*7+3,z=Math.floorDiv(c.z,7)*7+3;
                    cells.put(x+":"+z,new ChunkPos(x,z));
                }
                centers=List.copyOf(cells.values());
            }
            if(stage<0||s.getTickCount()-start>=55){
                if(stage>=0){
                    for(var c:plan)audit(l,c);
                    System.out.println("GODONE_SLAB_TOWN_STAGE index="+stage+" chunks="+scanned.size());
                }
                if(++stage>=centers.size()){
                    System.out.println("GODONE_SLAB_TOWN_RESULT planned="+plan.size()+" chunks="+scanned.size()
                        +" slabs="+slabs+" fixture="+fixtures+" contact="+noContact+" seam="+seams);
                    finished=true;m.execute(m::stop);return;
                }
                var c=centers.get(stage);
                p.teleportTo(l,c.getMiddleBlockX()+.5,115,c.getMiddleBlockZ()+.5,Set.of(),0,65);
                start=s.getTickCount();
            }
        });
    }
}

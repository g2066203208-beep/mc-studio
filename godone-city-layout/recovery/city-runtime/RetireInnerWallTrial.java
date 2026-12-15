package dev.realwalkers.city;

import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** One-time reversible cleanup of the obsolete development trial; never operates on arbitrary worlds. */
final class RetireInnerWallTrial {
    private record Work(InnerCityWall.Plan plan,int cursor,String status){}
    private static final Gson JSON=new Gson();
    private int cursor,removed;
    private boolean halted;
    static void register(){
        var a=new RetireInnerWallTrial();
        NeoForge.EVENT_BUS.addListener(a::tick);
    }
    private void tick(ServerTickEvent.Post e){
        var s=e.getServer();
        if(halted||s.getTickCount()%10!=0||s.getPlayerCount()==0||
            !CityStartupAdapter.isCanonicalWorld(s)||!Boolean.getBoolean("godone.city.retireInnerTrial"))return;
        var dir=s.getWorldPath(LevelResource.ROOT).resolve("data");
        if(!Files.isRegularFile(dir.resolve("godone-villager-cohesive-territory-v3.json")))return;
        var done=dir.resolve("godone-villager-inner-trial-retired-v1.json");
        var source=dir.resolve("godone-villager-inner-wall-v1.json");
        if(Files.isRegularFile(done)||!Files.isRegularFile(source))return;
        try{
            var w=JSON.fromJson(Files.readString(source),Work.class);
            if(!"COMPLETE".equals(w.status)||w.plan.rim().size()!=198||w.cursor!=198){halted=true;return;}
            var l=s.overworld();
            int end=Math.min(w.cursor,cursor+8);
            for(;cursor<end;cursor++){
                var c=w.plan.rim().get(cursor);
                var chunk=l.getChunkSource().getChunkNow(c.x()>>4,c.z()>>4);
                if(chunk==null)return;
                for(int dy=c.gate()?5:1;dy<=(c.gate()?6:5);dy++){
                    var pos=new BlockPos(c.x(),c.y()+dy,c.z());
                    var material=dy<=2?Blocks.COBBLESTONE:dy==5&&!c.gate()?Blocks.SPRUCE_FENCE:Blocks.SPRUCE_PLANKS;
                    if(chunk.getBlockState(pos).is(material)&&chunk.getBlockEntity(pos)==null&&l.setBlock(pos,Blocks.AIR.defaultBlockState(),3))removed++;
                }
            }
            if(cursor==w.cursor){
                CityStartupAdapter.publish(done,JSON.toJson(Map.of("status","RETIRED","removedMatchingTrialBlocks",removed)));
                LogUtils.getLogger().info("GODONE_INNER_WALL_TRIAL_RETIRED removed_matching_blocks={}",removed);
                halted=true;
            }
        }catch(Exception ex){halted=true;LogUtils.getLogger().warn("Inner wall trial cleanup stopped",ex);}
    }
}

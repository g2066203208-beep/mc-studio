package dev.realwalkers;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;

public final class NationRegionSaveCheck {
    private static void require(boolean value) {
        if(!value)throw new AssertionError("atomic country/road promotion");
    }
    private static SettlementMap.NationSite site(String name,String country, boolean capital,int x){
        return new SettlementMap.NationSite(name,country,capital,new BlockPos(x,1175,8));
    }
    private static SettlementMap.NationRoad road(String name,String from,String to,int a,int b){
        var chunks=new ArrayList<ChunkPos>();
        var nodes=new ArrayList<BlockPos>();
        for(int x=a>>4;x<=b>>4;x++)chunks.add(new ChunkPos(x,0));
        for(int x=a;x<=b;x++)nodes.add(new BlockPos(x,1175,8));
        return new SettlementMap.NationRoad(name,from,to,chunks,nodes);
    }
    public static void main(String[] args) {
        var west=site("west","green",true,8);
        var east=site("east","snow",true,488);
        var hamlet=site("hamlet","snow",false,648);
        var highway=road("highway","west","east",8,488);
        var branch=road("branch","east","hamlet",488,648);
        var plan=List.of(west,east,hamlet);
        var map=new SettlementMap();
        var swapped=road("wrong","west","hamlet",8,648);
        require(!map.installNationRegion(plan,List.of(highway,swapped)));
        require(map.road("highway")==null && map.town("west").isEmpty() && map.nationSite("east").isEmpty());
        var near=site("near","snow",true,472);
        require(!map.installNationRegion(List.of(west,near),List.of(road("nearway","west","near",8,472))));
        require(map.addTownChunk("old",new ChunkPos(12,12)));
        var conflict=site("old","snow",true,488);
        require(!map.installNationRegion(List.of(west,conflict),List.of(road("bad","west","old",8,488))));
        require(map.installNationRegion(plan,List.of(highway,branch)));
        require(!map.installNationRegion(plan,List.of(highway,branch)));
        var loaded=SettlementMap.load(map.save(new CompoundTag(),null),null);
        require(loaded.nationSite("hamlet").orElseThrow().equals(hamlet));
        require(loaded.nationSite("west").orElseThrow().capital());
        require(loaded.nodes("highway").size()==481 && loaded.nodes("branch").size()==161);
        require(loaded.town("old").contains(new ChunkPos(12,12)));
        System.out.println("Atomic two-capital/one-hamlet admission, repeat/territory/short-gap rejection, 642 route nodes and faction identity survive NBT.");
    }
}

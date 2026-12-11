package dev.realwalkers;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;

public final class VerifiedRoadSaveCheck {
    private static void require(boolean value) {
        if(!value)throw new AssertionError("verified road persistence");
    }
    public static void main(String[] args) {
        var map=new SettlementMap();
        require(map.addTownChunk("trail_west",new ChunkPos(-8,1)));
        require(map.addTownChunk("trail_east",new ChunkPos(8,1)));
        var chunks=new ArrayList<ChunkPos>();
        var nodes=new ArrayList<BlockPos>();
        for(int x=-8;x<=8;x++)chunks.add(new ChunkPos(x,1));
        for(int x=-120;x<=136;x++)nodes.add(new BlockPos(x,1174+(x+120)/20,24));
        require(!map.installVerifiedRoad("reversed","trail_east","trail_west",chunks,nodes));
        var broken=new ArrayList<>(nodes);
        broken.set(5,broken.get(5).above(2));
        require(!map.installVerifiedRoad("broke","trail_west","trail_east",chunks,broken));
        require(map.installVerifiedRoad("long_trail","trail_west","trail_east",chunks,nodes));
        require(!map.installVerifiedRoad("long_trail","trail_west","trail_east",chunks,nodes));
        map.installDefaults(new ChunkPos(0,10),new ChunkPos(4,10),List.of(new BlockPos(8,70,168),new BlockPos(72,70,168)));
        var encoded=map.save(new CompoundTag(),null);
        var loaded=SettlementMap.load(encoded,null);
        require(loaded.hasVerifiedNodes("long_trail"));
        require(loaded.complete(loaded.road("long_trail")));
        require(loaded.nodes("long_trail").equals(nodes));
        require(loaded.nodes("starter_lane").size()==2 && !loaded.hasVerifiedNodes("starter_lane"));
        encoded.getCompound("Roads").getCompound("long_trail").putLongArray("VerifiedNodes",new long[]{1,2});
        var damaged=SettlementMap.load(encoded,null);
        require(damaged.road("long_trail")==null && damaged.nodes("starter_lane").size()==2);
        var walker=new CompoundTag();
        walker.putString("Road","long_trail"); walker.putString("Phase","TO_A"); walker.putInt("Index",256);
        require(Commute.load(walker).save().getInt("Index")==256);
        System.out.println("257 native route nodes and commute index 256 survive NBT; legacy starter and corrupt-route rejection verified.");
    }
}

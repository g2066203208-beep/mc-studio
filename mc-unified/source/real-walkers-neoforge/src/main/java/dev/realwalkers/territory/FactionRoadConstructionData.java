package dev.realwalkers.territory;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Resume work after a reload; a blocked core is never marked complete. */
final class FactionRoadConstructionData extends SavedData {
    private static final Factory<FactionRoadConstructionData> FACTORY =
        new Factory<>(FactionRoadConstructionData::new,FactionRoadConstructionData::load);
    final Set<Long> done=new HashSet<>();
    static FactionRoadConstructionData get(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(FACTORY,"godone_curved_road_progress_v1");
    }
    private static FactionRoadConstructionData load(CompoundTag t,HolderLookup.Provider p){
        var s=new FactionRoadConstructionData();for(long v:t.getLongArray("Paved"))s.done.add(v);return s;
    }
    @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider p){
        t.putLongArray("Paved",done.stream().mapToLong(Long::longValue).sorted().toArray());return t;
    }
    void complete(long c){if(done.add(c))setDirty();}
}

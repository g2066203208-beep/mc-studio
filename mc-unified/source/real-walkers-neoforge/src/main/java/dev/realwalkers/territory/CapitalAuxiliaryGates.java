package dev.realwalkers.territory;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

public final class CapitalAuxiliaryGates extends SavedData{
    private static final Factory<CapitalAuxiliaryGates> FACTORY=new Factory<>(CapitalAuxiliaryGates::new,CapitalAuxiliaryGates::load,null);
    private List<VillageCapitalWalls.Gate> gates=List.of();
    static CapitalAuxiliaryGates get(ServerLevel w){return w.getDataStorage().computeIfAbsent(FACTORY,"godone_capital_auxiliary_gates");}
    public static List<VillageCapitalWalls.Gate> gates(ServerLevel w){return get(w).gates;}
    void finished(List<VillageCapitalWalls.Gate> opened){gates=List.copyOf(opened);setDirty();}
    static CapitalAuxiliaryGates load(CompoundTag tag,HolderLookup.Provider p){
        var out=new CapitalAuxiliaryGates();var a=tag.getIntArray("GateLocations");var found=new ArrayList<VillageCapitalWalls.Gate>();
        for(int i=0;i+2<a.length&&found.size()<4;i+=3)found.add(new VillageCapitalWalls.Gate(a[i],a[i+1],a[i+2]!=0));
        out.gates=List.copyOf(found);return out;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider p){
        var a=new int[gates.size()*3];int i=0;for(var g:gates){a[i++]=g.x();a[i++]=g.z();a[i++]=g.alongX()?1:0;}
        tag.putIntArray("GateLocations",a);return tag;
    }
}

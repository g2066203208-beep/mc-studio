package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import static dev.realwalkers.territory.NpcMerchantTrip.*;

/** Authoritative same-world job checkpoints; cargo always lives in native inventories, not this ledger. */
public final class NpcMerchantTripLedger extends SavedData {
    private static final Factory<NpcMerchantTripLedger> FACTORY=new Factory<>(NpcMerchantTripLedger::new,NpcMerchantTripLedger::load,null);
    private static final String KEY="godone_merchant_caravan_jobs";
    private static final int MAX_JOBS=512;
    private record Job(UUID wagon,UUID driver,State state){}
    private final Map<UUID,Job> jobs=new LinkedHashMap<>();
    private NpcMerchantTripLedger(){}
    public static NpcMerchantTripLedger get(ServerLevel level){
        if(!level.getServer().isSameThread())throw new IllegalStateException("server thread required");
        return level.getDataStorage().computeIfAbsent(FACTORY,KEY);
    }
    public synchronized Optional<State> state(Route r){
        var j=jobs.get(r.id());return owns(j,r)?Optional.of(j.state):Optional.empty();
    }
    public synchronized boolean register(Route r){
        if(jobs.size()>=MAX_JOBS||jobs.containsKey(r.id())||jobs.values().stream().anyMatch(v->
            v.state.phase()!=Phase.DISPATCH_COMPLETE&&(v.wagon.equals(r.wagon())||v.driver.equals(r.driver()))))return false;
        jobs.put(r.id(),new Job(r.wagon(),r.driver(),State.start()));setDirty();return true;
    }
    public synchronized Optional<Decision> observe(Route r,Testimony fact){
        var j=jobs.get(r.id());if(!owns(j,r))return Optional.empty();
        var d=next(r,j.state,fact);
        if(!d.state().equals(j.state)){jobs.put(r.id(),new Job(j.wagon,j.driver,d.state()));setDirty();}
        return Optional.of(d);
    }
    private static boolean owns(Job job,Route r){return job!=null&&job.wagon.equals(r.wagon())&&job.driver.equals(r.driver());}
    private static NpcMerchantTripLedger load(CompoundTag root,HolderLookup.Provider schemas){
        var out=new NpcMerchantTripLedger();var rows=root.getList("Jobs",Tag.TAG_COMPOUND);
        for(int i=0;i<Math.min(rows.size(),MAX_JOBS);i++){
            var r=rows.getCompound(i);
            try{
                var id=r.getUUID("Trip");var wagon=r.getUUID("Wagon");var driver=r.getUUID("Driver");
                var phase=Phase.valueOf(r.getString("Phase"));
                if(r.getLong("Revision")<0)continue;
                out.jobs.putIfAbsent(id,new Job(wagon,driver,new State(phase,r.getLong("Revision"),r.getBoolean("Backhaul"))));
            }catch(IllegalArgumentException ex){/* Refuse corrupt jobs rather than reconstructing cargo. */}
        }
        return out;
    }
    @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider schemas){
        var rows=new net.minecraft.nbt.ListTag();
        jobs.forEach((id,j)->{
            var r=new CompoundTag();r.putUUID("Trip",id);r.putUUID("Wagon",j.wagon);r.putUUID("Driver",j.driver);
            r.putString("Phase",j.state.phase().name());r.putLong("Revision",j.state.revision());r.putBoolean("Backhaul",j.state.backhaulLoaded());
            rows.add(r);
        });
        root.put("Jobs",rows);return root;
    }
}

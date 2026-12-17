package dev.realwalkers;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Typed, server-owned gameplay effects. The prose ledger is never parsed or executed as commands. */
@EventBusSubscriber(modid="realwalkers")
public final class DivineWorldRules {
    public enum PopulationMode { PREVENT, PURGE, RESTORE }
    private static final Set<String> MANAGED=Set.of("minecraft:pig","minecraft:cow","minecraft:sheep","minecraft:chicken");
    static final ResourceLocation ALL=ResourceLocation.fromNamespaceAndPath("godone","all");
    private static final int REMOVAL_BUDGET=16;
    public record PopulationRule(ResourceLocation entity,ResourceLocation scope,PopulationMode mode) {
        public PopulationRule {
            Objects.requireNonNull(entity);Objects.requireNonNull(scope);Objects.requireNonNull(mode);
            if(!MANAGED.contains(entity.toString()))throw new IllegalArgumentException("只支持已登记的家畜类型");
        }
        public String preview(){
            return switch(mode){
                case PREVENT->"禁止新出现；已有实体保留";
                case PURGE->"移除审核点名的现有实体，并禁止新增；撤销不复活";
                case RESTORE->"允许重新出现；不生成或复活实体";
            }+" · "+entity+" · "+(scope.equals(ALL)?"所有维度":scope.toString());
        }
        CompoundTag save(){var n=new CompoundTag();n.putString("Entity",entity.toString());n.putString("Scope",scope.toString());n.putString("Mode",mode.name());return n;}
        static PopulationRule load(CompoundTag n){
            if(n.isEmpty())return null;
            try{return new PopulationRule(ResourceLocation.tryParse(n.getString("Entity")),
                ResourceLocation.tryParse(n.getString("Scope")),PopulationMode.valueOf(n.getString("Mode")));}
            catch(IllegalArgumentException|NullPointerException e){return null;}
        }
    }
    private record Scope(ResourceLocation entity,ResourceLocation dimension){}
    private record Indexed(PopulationRule rule,int position,Set<UUID> targets){}
    static final class Index {
        private final Map<Scope,Indexed> data=new HashMap<>();
        void append(PopulationRule r,int i){append(r,i,List.of());}
        void append(PopulationRule r,int i,List<UUID> targets){
            if(r!=null)data.put(new Scope(r.entity,r.scope),new Indexed(r,i,Set.copyOf(targets)));
        }
        private Indexed entry(ResourceLocation entity,ResourceLocation dimension){
            var any=data.get(new Scope(entity,ALL));var local=data.get(new Scope(entity,dimension));
            return local!=null&&(any==null||local.position>any.position)?local:any;
        }
        PopulationRule at(ResourceLocation entity,ResourceLocation dimension){
            var e=entry(entity,dimension);return e==null?null:e.rule;
        }
        boolean targeted(ResourceLocation entity,ResourceLocation dimension,UUID id){
            var row=entry(entity,dimension);
            return row!=null&&row.rule.mode==PopulationMode.PURGE&&row.targets.contains(id);
        }
        boolean blocks(ResourceLocation entity,ResourceLocation dimension,boolean fromDisk){
            var r=at(entity,dimension);
            return r!=null&&r.mode!=PopulationMode.RESTORE&&!fromDisk;
        }
    }
    private static final class Runtime {
        final Index index=new Index();
        int indexed;
        final ArrayDeque<Removal> pending=new ArrayDeque<>();
        final Set<Removal> queued=new HashSet<>();
    }
    private record Removal(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,UUID id){}
    private static final Map<MinecraftServer,Runtime> RUNTIMES=new WeakHashMap<>();
    private static Runtime runtime(MinecraftServer s){
        var r=RUNTIMES.computeIfAbsent(s,key->new Runtime());
        var laws=DivineLawCouncil.get(s).laws;
        if(r.indexed>laws.size()){r.index.data.clear();r.indexed=0;}
        while(r.indexed<laws.size()){r.index.append(laws.get(r.indexed).rule(),r.indexed,laws.get(r.indexed).purgeTargets());r.indexed++;}
        return r;
    }
    /** Effective setting exposed to gameplay modules. An unrecognized type has no active rule. */
    public static Optional<PopulationRule> population(MinecraftServer s,ResourceLocation entity,ResourceLocation dimension){
        return Optional.ofNullable(runtime(s).index.at(entity,dimension));
    }
    static boolean knownScope(MinecraftServer s,ResourceLocation scope){
        if(ALL.equals(scope))return true;
        for(var l:s.getAllLevels())if(l.dimension().location().equals(scope))return true;
        return false;
    }
    static boolean canSchedule(MinecraftServer s,PopulationRule rule){
        if(!knownScope(s,rule.scope))return false;
        return population(s,rule.entity,rule.scope).map(old->!old.equals(rule)).orElse(rule.mode!=PopulationMode.RESTORE);
    }
    static List<UUID> collectTargets(MinecraftServer s,PopulationRule rule){
        if(rule==null||rule.mode!=PopulationMode.PURGE)return List.of();
        if(rule.scope.equals(ALL))return null;
        var ids=new ArrayList<UUID>();
        for(var level:s.getAllLevels())if(rule.scope.equals(level.dimension().location())){
            for(var entity:level.getAllEntities()){
                if(!entity.isAlive()||!BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).equals(rule.entity))continue;
                if(ids.size()==DivineProposalPolicy.PURGE_VISIBLE_LIMIT)return null;
                ids.add(entity.getUUID());
            }
            return List.copyOf(ids);
        }
        return null;
    }
    static void enacted(MinecraftServer s,PopulationRule rule,List<UUID> targets){
        if(rule==null)return;
        var r=runtime(s);
        if(rule.mode==PopulationMode.PURGE)for(var level:s.getAllLevels()){
            if(!rule.scope.equals(level.dimension().location()))continue;
            for(var id:targets){
                var job=new Removal(level.dimension(),id);
                if(r.queued.add(job))r.pending.add(job);
            }
        }
    }
    @SubscribeEvent public static void entering(EntityJoinLevelEvent e){
        if(!(e.getLevel() instanceof ServerLevel l))return;
        var entity=e.getEntity();
        var type=BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if(!MANAGED.contains(type.toString()))return;
        var index=runtime(l.getServer()).index;
        if(index.blocks(type,l.dimension().location(),e.loadedFromDisk())||
           e.loadedFromDisk()&&index.targeted(type,l.dimension().location(),entity.getUUID())){
            if(e.loadedFromDisk())entity.discard();
            e.setCanceled(true);
        }
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();var r=RUNTIMES.get(s);if(r==null)return;
        for(int i=0;i<REMOVAL_BUDGET&&!r.pending.isEmpty();i++){
            var job=r.pending.remove();r.queued.remove(job);
            var l=s.getLevel(job.dimension);if(l==null)continue;
            Entity entity=l.getEntity(job.id);if(entity==null)continue;
            var t=BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
            if(runtime(s).index.targeted(t,l.dimension().location(),entity.getUUID()))entity.discard();
        }
    }
}

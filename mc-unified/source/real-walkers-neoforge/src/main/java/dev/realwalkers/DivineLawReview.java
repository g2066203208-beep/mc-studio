package dev.realwalkers;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import static dev.realwalkers.DivineWorldRules.*;

/** Deterministic NPC review using facts available to the simulation; no LLM or random vote roll. */
final class DivineLawReview {
    record Evidence(int observed,int densestChunk) {}
    record Decision(DivineLawCouncil.Vote vote,String reason) {}
    private static final int CROWD_THRESHOLD=24; // gameplay threshold, not a claim about unloaded herds
    static Map<ResourceLocation,Evidence> snapshot(MinecraftServer s,PopulationRule r){
        var facts=new HashMap<ResourceLocation,Evidence>();
        if(r==null)return facts;
        for(var l:s.getAllLevels()){
            if(!r.scope().equals(ALL)&&!r.scope().equals(l.dimension().location()))continue;
            var chunks=new HashMap<Long,Integer>();
            int observed=0,max=0;
            for(var e:l.getAllEntities()){
                if(!e.isAlive()||!BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).equals(r.entity()))continue;
                observed++;max=Math.max(max,chunks.merge(e.chunkPosition().toLong(),1,Integer::sum));
            }
            facts.put(l.dimension().location(),new Evidence(observed,max));
        }
        return Map.copyOf(facts);
    }
    static Decision decide(PopulationMode mode,boolean affected,boolean livelihood,boolean civic,Evidence local,boolean restriction){
        if(!affected||local==null)return new Decision(DivineLawCouncil.Vote.ABSTAIN,"不在代理人的辖区，或没有本地证据");
        return switch(mode){
            case PURGE->livelihood||civic||local.observed>0
                ?new Decision(DivineLawCouncil.Vote.NO,livelihood?"保护当地生产":"清除不可逆；应优先限制新增")
                :new Decision(DivineLawCouncil.Vote.ABSTAIN,"没有授权代表当地生产或公共秩序");
            case PREVENT->{
                if(livelihood&&local.observed>0)yield new Decision(DivineLawCouncil.Vote.NO,"影响当地生产");
                if(local.densestChunk>=CROWD_THRESHOLD)yield new Decision(DivineLawCouncil.Vote.YES,"发现明确的局部拥挤，支持保留现有实体、只限新增");
                yield new Decision(DivineLawCouncil.Vote.ABSTAIN,"没有发现足够的拥挤证据");
            }
            case RESTORE->restriction&&(livelihood||civic||local.densestChunk<CROWD_THRESHOLD)
                ?new Decision(DivineLawCouncil.Vote.YES,"解除本地已生效的限制")
                :new Decision(DivineLawCouncil.Vote.ABSTAIN,"没有与本地职责相关的现行限制");
        };
    }
    static Decision consider(MinecraftServer s,DivineMeeting meeting,Walker w,PopulationRule r,Map<ResourceLocation,Evidence> facts){
        var origin=meeting.returns.get(w.getUUID());
        if(origin==null)return new Decision(DivineLawCouncil.Vote.ABSTAIN,"没有可核实的原辖区");
        var local=origin.dimension().location();
        String role=w.getPersistentData().getCompound("GodoneTownDay").getString("Role");
        boolean livelihood=role.equals("FARMER")||role.equals("SHOPKEEPER");
        boolean civic=CityPatrols.ownsMotion(w);
        boolean restricted=DivineWorldRules.population(s,r.entity(),local).map(a->a.mode()!=PopulationMode.RESTORE).orElse(false);
        return decide(r.mode(),r.scope().equals(ALL)||r.scope().equals(local),livelihood,civic,facts.get(local),restricted);
    }
}

package dev.realwalkers;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import static dev.realwalkers.DivineWorldRules.*;

/** Adapter-side admission. Unknown effects never run with a synthetic operator command source. */
final class DivineProposalPolicy {
    record Assessment(boolean admissible,String detail,int observed){}
    static final int PURGE_VISIBLE_LIMIT=32;
    static Assessment classify(PopulationRule rule,Map<ResourceLocation,DivineLawReview.Evidence> facts,boolean compatible){
        int observed=facts.values().stream().mapToInt(DivineLawReview.Evidence::observed).sum();
        if(!compatible)return new Assessment(false,"与现行设置重复、没有可解除的限制，或目标范围不存在。",observed);
        if(rule.mode()==PopulationMode.PURGE&&rule.scope().equals(ALL))
            return new Assessment(false,"拒绝跨维度清除：未加载区域影响无法核对。可改为限制新增或仅选择一个维度。",observed);
        if(rule.mode()==PopulationMode.PURGE&&observed>PURGE_VISIBLE_LIMIT)
            return new Assessment(false,"已加载区域就超过 "+PURGE_VISIBLE_LIMIT+" 个目标，拒绝批量清除。请改为只限制新增。",observed);
        if(rule.mode()==PopulationMode.PURGE)
            return new Assessment(true,"高影响：清除不可恢复；只点名审核通过时已加载的目标，当前见到 "+observed+" 个。未加载的旧实体不动。",observed);
        return new Assessment(true,rule.mode()==PopulationMode.RESTORE?
            "解除限制，不会复活或凭空增加生物。":
            "只拦新增，保留现有实体。已加载区域见到 "+observed+" 个目标。",observed);
    }
    static Assessment review(MinecraftServer s,PopulationRule rule){
        if(!knownScope(s,rule.scope()))return new Assessment(false,"目标维度不存在。",0);
        return classify(rule,DivineLawReview.snapshot(s,rule),canSchedule(s,rule));
    }
}

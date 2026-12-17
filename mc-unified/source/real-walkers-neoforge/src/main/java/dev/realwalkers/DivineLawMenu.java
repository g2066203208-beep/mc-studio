package dev.realwalkers;

import java.util.*;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import static dev.realwalkers.DivineWorldRules.*;

/** Click-through composition without allowing prose to act as code. Every step rechecks the speaker. */
final class DivineLawMenu {
    private static final String MENU="/council_law menu";
    private static final Map<String,String> ANIMALS=Map.of("minecraft:pig","猪","minecraft:cow","牛",
        "minecraft:sheep","羊","minecraft:chicken","鸡");
    private static Component button(String label,String command){
        return Component.literal("["+label+"]").withStyle(s->s.withColor(ChatFormatting.GOLD)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,command))
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,Component.literal(label))));
    }
    static void offer(ServerPlayer p){
        p.sendSystemMessage(Component.literal("神明会议 · 轮到你发言  ").append(button("组合法令","/council_law panel"))
            .append("  ").append(button("跳过发言","/council pass")));
    }
    static void inviteVote(ServerPlayer p,String consequence){
        p.sendSystemMessage(Component.literal("律法表决 · "+consequence+"  ")
            .append(button("赞成","/council_law vote yes")).append("  ")
            .append(button("反对","/council_law vote no")).append("  ")
            .append(button("弃权","/council_law vote abstain")));
    }
    private static boolean entitled(ServerPlayer p){
        return p.getServer()!=null&&!DivineLawCouncil.onVote(p.getServer())&&
            DivineCouncilSpeech.currentSpeaker(p.getServer()).map(x->x.proxy().id().equals(p.getUUID())).orElse(false);
    }
    static boolean panel(ServerPlayer p){
        if(!entitled(p))return false;
        DivineCouncilSpeech.reserveProposalTime(p);
        return DivineProposalPacket.send(p,new DivineProposalPacket("","",false));
    }
    static boolean reviewPanel(ServerPlayer p,PopulationRule rule){
        if(!entitled(p))return false;
        var s=p.getServer();var audit=DivineProposalPolicy.review(s,rule);var m=DivineMeeting.get(s);
        var facts=DivineLawReview.snapshot(s,rule);
        var msg=new StringBuilder(rule.preview()).append("\n").append(audit.detail());
        var totals=new EnumMap<DivineLawCouncil.Vote,Integer>(DivineLawCouncil.Vote.class);
        var comments=new ArrayList<String>();
        for(var el:DivineLawCouncil.assemble(s,m,p.getUUID())){
            if(el.player()||!(DivineMeeting.resolve(s,new DivineMeeting.Proxy(el.proxy(),false)) instanceof Walker w))continue;
            var decision=DivineLawReview.consider(s,m,w,rule,facts);
            totals.merge(decision.vote(),1,Integer::sum);
            if(comments.size()<5)comments.add(el.deity()+" · "+switch(decision.vote()){case YES->"支持";case NO->"反对";case ABSTAIN->"弃权";}+"："+decision.reason());
        }
        msg.append("\nNPC 意向：支持 ").append(totals.getOrDefault(DivineLawCouncil.Vote.YES,0))
            .append(" · 反对 ").append(totals.getOrDefault(DivineLawCouncil.Vote.NO,0)).append(" · 弃权 ")
            .append(totals.getOrDefault(DivineLawCouncil.Vote.ABSTAIN,0));
        for(var c:comments)msg.append("\n").append(c);
        return DivineProposalPacket.send(p,new DivineProposalPacket(rule.entity()+" "+key(rule.mode())+" "+rule.scope(),msg.toString(),audit.admissible()));
    }
    static LiteralArgumentBuilder<CommandSourceStack> build(){
        var root=Commands.literal("menu").executes(c->{
            var p=c.getSource().getPlayerOrException();if(!entitled(p))return 0;
            DivineCouncilSpeech.reserveProposalTime(p);
            var line=Component.literal("种群规则 · 选择对象  ");
            ANIMALS.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(a->line.append(button(a.getValue(),MENU+" "+a.getKey())).append("  "));
            p.sendSystemMessage(line);return 1;
        });
        var animal=Commands.argument("entity",ResourceLocationArgument.id()).executes(c->{
            var p=c.getSource().getPlayerOrException();var t=ResourceLocationArgument.getId(c,"entity");
            if(!entitled(p)||!ANIMALS.containsKey(t.toString()))return 0;
            var line=Component.literal("对象 · "+ANIMALS.get(t.toString())+"  选择动作  ");
            for(var mode:PopulationMode.values())line.append(button(label(mode),MENU+" "+t+" "+key(mode))).append("  ");
            p.sendSystemMessage(line);return 1;
        });
        for(var mode:PopulationMode.values()){
            var action=Commands.literal(key(mode)).executes(c->{
                var p=c.getSource().getPlayerOrException();var t=ResourceLocationArgument.getId(c,"entity");
                if(!entitled(p)||!ANIMALS.containsKey(t.toString()))return 0;
                String next=MENU+" "+t+" "+key(mode)+" ";
                var line=Component.literal("动作 · "+label(mode)+"  选择范围  ")
                    .append(button("所有维度",next+DivineWorldRules.ALL));
                for(var l:p.getServer().getAllLevels()){
                    var id=l.dimension().location();
                    line.append("  ").append(button(scopeName(id),next+id));
                }
                p.sendSystemMessage(line);return 1;
            });
            action.then(Commands.argument("scope",ResourceLocationArgument.id()).executes(c->{
                var p=c.getSource().getPlayerOrException();var t=ResourceLocationArgument.getId(c,"entity");
                var scope=ResourceLocationArgument.getId(c,"scope");
                if(!entitled(p)||!ANIMALS.containsKey(t.toString())||!knownScope(p.getServer(),scope))return 0;
                var rule=new PopulationRule(t,scope,mode);
                var server=p.getServer();
                var audit=DivineProposalPolicy.review(server,rule);
                p.sendSystemMessage(Component.literal("影响审查 · "+audit.detail()));
                if(!audit.admissible()){
                    p.sendSystemMessage(button("改为只限制新增",MENU+" "+t+" prevent "+scope));
                    return 1;
                }
                var meeting=DivineMeeting.get(server);var facts=DivineLawReview.snapshot(server,rule);
                p.sendSystemMessage(Component.literal("后果预览 · "+rule.preview()));
                int shown=0,total=0;
                var summary=new EnumMap<DivineLawCouncil.Vote,Integer>(DivineLawCouncil.Vote.class);
                for(var elector:DivineLawCouncil.assemble(server,meeting,p.getUUID())){
                    if(elector.player()||!(DivineMeeting.resolve(server,new DivineMeeting.Proxy(elector.proxy(),false)) instanceof Walker w))continue;
                    var decision=DivineLawReview.consider(server,meeting,w,rule,facts);
                    total++;summary.merge(decision.vote(),1,Integer::sum);
                    if(shown<8){p.sendSystemMessage(Component.literal(elector.deity()+"："+
                        switch(decision.vote()){case YES->"支持";case NO->"反对";case ABSTAIN->"弃权";}+" · "+decision.reason()));shown++;}
                }
                if(total>0)p.sendSystemMessage(Component.literal("在席 NPC 意向：支持 "+summary.getOrDefault(DivineLawCouncil.Vote.YES,0)+
                    " · 反对 "+summary.getOrDefault(DivineLawCouncil.Vote.NO,0)+" · 弃权 "+summary.getOrDefault(DivineLawCouncil.Vote.ABSTAIN,0)));
                var options=Component.literal("修改后可以重新看各席意见  ");
                if(mode==PopulationMode.PURGE)options.append(button("改为只限制新增",MENU+" "+t+" prevent "+scope)).append("  ");
                options.append(button("重选范围",MENU+" "+t+" "+key(mode))).append("  ")
                    .append(button("送交表决","/council_law population "+key(mode)+" "+t+" "+scope));
                p.sendSystemMessage(options);
                return 1;
            }));
            animal.then(action);
        }
        return root.then(animal);
    }
    private static String key(PopulationMode m){return m.name().toLowerCase(Locale.ROOT);}
    private static String label(PopulationMode m){return switch(m){case PREVENT->"禁止新增";case PURGE->"移除现有并禁止新增";case RESTORE->"解除限制";};}
    private static String scopeName(ResourceLocation id){return switch(id.toString()){
        case "minecraft:overworld"->"主世界";case "minecraft:the_nether"->"下界";case "minecraft:the_end"->"末地";
        case "angel_cloud_gate:heaven"->"天界";default->id.toString();};}
}

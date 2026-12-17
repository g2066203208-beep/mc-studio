package dev.realwalkers;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import dev.realwalkers.DivineWorldRules.PopulationRule;
import dev.realwalkers.DivineWorldRules.PopulationMode;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** World's append-only council law register. Proposals are text records, never commands. */
@EventBusSubscriber(modid="realwalkers")
public final class DivineLawCouncil extends SavedData {
    static final Factory<DivineLawCouncil> FACTORY=new Factory<>(DivineLawCouncil::new,DivineLawCouncil::load,null);
    static final int MAX_ELECTORS=DivineGalleryAttendance.RANK_CAPACITY-1,MAX_LAWS=512,WINDOW=600;
    enum Vote { YES,NO,ABSTAIN }
    enum Outcome { OPEN,PASSED,REJECTED,ABORTED }
    enum Motion {
        CUSTOM(""),
        POPULATION(""),
        EVIDENCE("城镇执行拘押须有可核验的证据或目击，不能仅凭声望。"),
        SAFE_ROADS("城镇的人行道和商旅车道应保持畅通，不得长期堆货。");
        final String text;Motion(String text){this.text=text;}
    }
    record Elector(String deity,UUID proxy,boolean player,int seat){}
    record Law(UUID id,String title,String deity,int forVotes,int votesAgainst,int abstained,int entitled,long decidedAt,PopulationRule rule,List<UUID> purgeTargets) {
        Law(UUID id,String title,String deity,int yes,int no,int abstained,int entitled,long decidedAt,PopulationRule rule){
            this(id,title,deity,yes,no,abstained,entitled,decidedAt,rule,List.of());
        }
        Law{purgeTargets=List.copyOf(purgeTargets);}
    }
    static final class Ballot {
        final UUID id,proposer;
        final String deity,text;
        final Motion motion;
        PopulationRule rule;
        List<UUID> namedTargets=List.of();
        transient Map<net.minecraft.resources.ResourceLocation,DivineLawReview.Evidence> evidence;
        final long meeting,opened,until;
        final LinkedHashMap<UUID,Elector> electorate=new LinkedHashMap<>();
        final Map<UUID,Vote> votes=new LinkedHashMap<>();
        Ballot(UUID id,UUID proposer,String deity,String text,Motion motion,long meeting,long opened,long until,List<Elector> people){
            this.id=id;this.proposer=proposer;this.deity=deity;this.text=text;this.motion=motion;this.meeting=meeting;this.opened=opened;this.until=until;
            for(var e:people)if(electorate.size()<MAX_ELECTORS&&!proposer.equals(e.proxy)
                    &&!deity.equals(e.deity)&&electorate.values().stream().noneMatch(v->v.deity.equals(e.deity)))electorate.putIfAbsent(e.proxy,e);
        }
        int count(Vote kind){return (int)votes.values().stream().filter(kind::equals).count();}
        boolean vote(UUID person,Vote v){return electorate.containsKey(person)&&votes.putIfAbsent(person,v)==null;}
        Outcome outcome(long now){
            if((long)count(Vote.YES)*2>electorate.size())return Outcome.PASSED;
            return now>=until||votes.size()==electorate.size()?Outcome.REJECTED:Outcome.OPEN;
        }
    }
    Ballot active;
    final List<Law> laws=new ArrayList<>();
    Outcome last=Outcome.OPEN;
    long closed;
    final Set<String> npcSuggested=new HashSet<>();
    final EnumSet<Motion> npcMotions=EnumSet.noneOf(Motion.class);
    long proposedSession;
    long playerProposalSession;
    final Set<UUID> playerProposed=new HashSet<>();
    static DivineLawCouncil get(MinecraftServer s){return s.overworld().getDataStorage().computeIfAbsent(FACTORY,"godone_divine_laws");}
    static boolean onVote(MinecraftServer s){return get(s).active!=null;}
    static String words(String raw){
        var b=new StringBuilder();
        raw.strip().codePoints().filter(c->!Character.isISOControl(c)&&Character.getType(c)!=Character.FORMAT).limit(96).forEach(b::appendCodePoint);
        return b.toString().strip();
    }
    static boolean present(MinecraftServer s,DivineMeeting d,DivineMeeting.Seat a){
        Entity who=DivineMeeting.resolve(s,a.proxy());
        return who!=null&&who.isAlive()&&who.level() instanceof net.minecraft.server.level.ServerLevel l&&l.dimension().equals(angelgate.Gate.HEAVEN)
                &&d.arrived.contains(who.getUUID())&&DivineGalleryAttendance.physicallyHere(l,d.hall,a);
    }
    static List<Elector> assemble(MinecraftServer s,DivineMeeting m,UUID proposer){
        // Agenda includes both tiers. An occupied gallery chair is a voter, not a speaker.
        return m.agenda.stream().filter(a->!a.proxy().id().equals(proposer)&&present(s,m,a))
            .map(a->new Elector(a.deity(),a.proxy().id(),a.proxy().player(),a.office())).toList();
    }
    static boolean propose(MinecraftServer s,UUID initiator,Motion type,String raw){
        return propose(s,initiator,type,raw,null);
    }
    static boolean propose(MinecraftServer s,UUID initiator,Motion type,String raw,PopulationRule rule){
        var m=DivineMeeting.get(s);var d=get(s);var now=DivineMeeting.clock(s);
        var speaker=DivineCouncilSpeech.currentSpeaker(s).orElse(null);
        if(d.active!=null||m.due==0||now<m.due||d.laws.size()>=MAX_LAWS||speaker==null
                ||!speaker.proxy().id().equals(initiator)||!present(s,m,speaker))return false;
        var text=words(type==Motion.POPULATION&&rule!=null?rule.preview():type.text);
        if(text.isEmpty()||type==Motion.POPULATION&&rule==null||type!=Motion.POPULATION&&rule!=null
            ||rule==null&&d.laws.stream().anyMatch(x->x.rule==null&&x.title.equals(text)))return false;
        if(rule!=null&&!DivineProposalPolicy.review(s,rule).admissible())return false;
        if(speaker.proxy().player()&&d.playerProposalSession==m.due&&d.playerProposed.contains(initiator))return false;
        var ballot=new Ballot(UUID.randomUUID(),initiator,speaker.deity(),text,type,m.due,now,now+WINDOW,assemble(s,m,initiator));
        if(ballot.electorate.isEmpty())return false;
        ballot.rule=rule;
        var targets=DivineWorldRules.collectTargets(s,rule);if(targets==null)return false;
        ballot.namedTargets=targets;
        if(rule!=null)ballot.evidence=DivineLawReview.snapshot(s,rule);
        if(speaker.proxy().player()){
            if(d.playerProposalSession!=m.due){d.playerProposalSession=m.due;d.playerProposed.clear();}
            d.playerProposed.add(initiator);
        }
        d.active=ballot;d.setDirty();
        var preview=text.codePoints().limit(17).collect(StringBuilder::new,StringBuilder::appendCodePoint,StringBuilder::append).toString();
        announce(s,m,"提案："+preview+(preview.equals(text)?"":"…"),0xe9d7a7,rule==null?"文字记录，不自动执行":rule.preview());
        for(var el:ballot.electorate.values())if(el.player&&s.getPlayerList().getPlayer(el.proxy) instanceof ServerPlayer voter)
            DivineLawMenu.inviteVote(voter,rule==null?text+"（仅记录）":rule.preview());
        return true;
    }
    /** Only existing authored proposals may be put forward automatically by NPCs. */
    static boolean npcSuggestion(MinecraftServer s,DivineMeeting.Seat speaker){
        var d=get(s);var m=DivineMeeting.get(s);
        if(speaker.proxy().player()||m.due==0)return false;
        if(d.proposedSession!=m.due){d.proposedSession=m.due;d.npcSuggested.clear();d.npcMotions.clear();d.setDirty();}
        if(!d.npcSuggested.add(speaker.deity()))return false;
        d.setDirty();
        for(var motion:List.of(Motion.EVIDENCE,Motion.SAFE_ROADS))
            if(!d.npcMotions.contains(motion)&&propose(s,speaker.proxy().id(),motion,"")){
                d.npcMotions.add(motion);d.setDirty();return true;
            }
        return false;
    }
    static Vote npcVote(Motion motion,Walker agent){
        return switch(motion){
            case EVIDENCE -> Vote.YES; // explicit benign verification rule, not approval of arbitrary text
            case SAFE_ROADS -> CityPatrols.ownsMotion(agent)||agent.getPersistentData().contains("GodoneTownDay")?Vote.YES:Vote.ABSTAIN;
            case CUSTOM,POPULATION -> Vote.ABSTAIN;
        };
    }
    static boolean actualElector(MinecraftServer s,DivineMeeting d,Elector e){
        return d.agenda.stream().anyMatch(a->a.proxy().id().equals(e.proxy)&&a.deity().equals(e.deity)&&present(s,d,a));
    }
    static void announce(MinecraftServer s,DivineMeeting m,String what,int ink,String hint){
        var heaven=s.getLevel(angelgate.Gate.HEAVEN);
        if(heaven==null||m.hall==null||!heaven.hasChunkAt(m.hall))return;
        var pos=net.minecraft.world.phys.Vec3.atCenterOf(DivineGallery.tableCenter(m.hall).above(3));
        var first=PixelDialogue.make(heaven,what,ink,pos);
        var second=PixelDialogue.make(heaven,hint,0xe5effa,pos.subtract(0,.46,0));
        if(first!=null)LawBubbles.ttl(heaven,first,m.due,what.startsWith("提案")?600:100);
        if(second!=null)LawBubbles.ttl(heaven,second,m.due,what.startsWith("提案")?600:100);
    }
    static final class LawBubbles {
        record Fade(UUID id,net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,long until,long meeting){}
        static final Map<MinecraftServer,List<Fade>> FADES=new WeakHashMap<>();
        static void ttl(net.minecraft.server.level.ServerLevel l,Entity text,long meeting,long span){
            text.addTag("godone_law_council_caption");
            FADES.computeIfAbsent(l.getServer(),s->new ArrayList<>()).add(new Fade(text.getUUID(),l.dimension(),DivineMeeting.clock(l.getServer())+span,meeting));
        }
        static void sweep(MinecraftServer s,long now){
            var list=FADES.get(s);if(list==null)return;
            for(var i=list.iterator();i.hasNext();){
                var item=i.next();if(item.until>now)continue;
                var l=s.getLevel(item.dimension);if(l!=null&&l.getEntity(item.id)!=null)l.getEntity(item.id).discard();
                i.remove();
            }
        }
        static void clear(MinecraftServer s,long meeting){
            var list=FADES.get(s);if(list==null)return;
            for(var i=list.iterator();i.hasNext();){
                var item=i.next();if(item.meeting!=meeting)continue;
                var l=s.getLevel(item.dimension);if(l!=null&&l.getEntity(item.id)!=null)l.getEntity(item.id).discard();
                i.remove();
            }
        }
    }
    @SubscribeEvent public static void cleanupCaption(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e){
        if(e.loadedFromDisk()&&e.getLevel() instanceof net.minecraft.server.level.ServerLevel&&e.getEntity().getTags().contains("godone_law_council_caption")){
            e.getEntity().discard();e.setCanceled(true);
        }
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();long now=DivineMeeting.clock(s);if(now%10!=0)return;
        LawBubbles.sweep(s,now);
        var d=get(s);var b=d.active;if(b==null)return;
        var m=DivineMeeting.get(s);
        if(m.due!=b.meeting){d.close(s,m,b,Outcome.ABORTED,now);return;}
        if(now<b.until) {
            int processed=0;
            for(var v:b.electorate.values()){
                if(processed>=8)break;
                if(v.player||b.votes.containsKey(v.proxy)||now<b.opened+40||!actualElector(s,m,v))continue;
                if(DivineMeeting.resolve(s,new DivineMeeting.Proxy(v.proxy,false)) instanceof Walker w){
                    Vote pick;
                    if(b.rule==null)pick=npcVote(b.motion,w);
                    else{
                        if(b.evidence==null)b.evidence=DivineLawReview.snapshot(s,b.rule);
                        var decision=DivineLawReview.consider(s,m,w,b.rule,b.evidence);pick=decision.vote();
                        System.out.println("GODONE_LAW_NPC deity="+v.deity+" vote="+pick+" reason="+decision.reason());
                    }
                    if(b.vote(v.proxy,pick)){processed++;d.setDirty();}
                }
            }
        }
        var outcome=b.outcome(now);if(outcome!=Outcome.OPEN)d.close(s,m,b,outcome,now);
    }
    void close(MinecraftServer s,DivineMeeting m,Ballot b,Outcome out,long now){
        if(active!=b)return;
        int yes=b.count(Vote.YES),no=b.count(Vote.NO),abstain=b.electorate.size()-yes-no;
        var targets=b.namedTargets;
        if(out==Outcome.PASSED&&b.rule!=null&&b.rule.mode()==PopulationMode.PURGE&&
            (!DivineProposalPolicy.review(s,b.rule).admissible()||!DivineWorldRules.knownScope(s,b.rule.scope()))){
            out=Outcome.ABORTED;announce(s,m,"数量或范围已变化，本案未执行",0xf0c0b3,"请重新审查范围");
        }
        if(out==Outcome.PASSED&&laws.size()<MAX_LAWS){
            laws.add(new Law(b.id,b.text,b.deity,yes,no,abstain,b.electorate.size(),now,b.rule,targets));
            DivineWorldRules.enacted(s,b.rule,targets);
            m.influence.enacted(b.deity);m.setDirty();
        }
        LawBubbles.clear(s,b.meeting);
        if(out!=Outcome.ABORTED)announce(s,m,out==Outcome.PASSED?(b.rule==null?"议案通过，已存条文":"议案通过，规则已生效"):"议案未通过",out==Outcome.PASSED?0xeadd9a:0xf0c0b3,
                "赞成 "+yes+" · 有权 "+b.electorate.size());
        active=null;last=out;closed=now;setDirty();
        System.out.println("GODONE_LAW_BALLOT verdict="+out+" yes="+yes+" no="+no+" voters="+b.electorate.size());
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        var root=Commands.literal("council_law");
        root.then(DivineLawMenu.build());
        root.then(Commands.literal("panel").executes(c->DivineLawMenu.panel(c.getSource().getPlayerOrException())?1:0));
        var reviewMenu=Commands.literal("review");
        for(var mode:PopulationMode.values())reviewMenu.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT))
            .then(Commands.argument("entity",ResourceLocationArgument.id()).then(Commands.argument("scope",ResourceLocationArgument.id()).executes(c->{
                var p=c.getSource().getPlayerOrException();
                try{return DivineLawMenu.reviewPanel(p,new PopulationRule(ResourceLocationArgument.getId(c,"entity"),
                    ResourceLocationArgument.getId(c,"scope"),mode))?1:0;}
                catch(IllegalArgumentException e1){return 0;}
            }))));
        root.then(reviewMenu);
        root.then(Commands.literal("preview").executes(c->{
            var d=get(c.getSource().getServer());var b=d.active;
            if(b==null)return 0;
            c.getSource().sendSuccess(()->Component.literal(b.text+" ★ "+(b.rule==null?"仅记录，不触发玩法":b.rule.preview())),false);
            return 1;
        }));
        var population=Commands.literal("population");
        for(var mode:PopulationMode.values()){
            population.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT))
              .then(Commands.argument("entity",ResourceLocationArgument.id())
              .then(Commands.argument("scope",ResourceLocationArgument.id()).executes(c->{
                var p=c.getSource().getPlayerOrException();
                try{
                    var rule=new PopulationRule(ResourceLocationArgument.getId(c,"entity"),ResourceLocationArgument.getId(c,"scope"),mode);
                    var review=DivineProposalPolicy.review(p.getServer(),rule);
                if(!review.admissible()){c.getSource().sendFailure(Component.literal(review.detail()));return 0;}
                if(!propose(p.getServer(),p.getUUID(),Motion.POPULATION,rule.preview(),rule)){
                        c.getSource().sendFailure(Component.literal("当前不能提案，或该规则已生效、范围不存在。"));return 0;
                    }
                    c.getSource().sendSuccess(()->Component.literal("提交表决："+rule.preview()),false);
                    return 1;
                }catch(IllegalArgumentException e1){c.getSource().sendFailure(Component.literal(e1.getMessage()));return 0;}
              }))));
        }
        root.then(population);
        root.then(Commands.literal("effective").then(Commands.argument("entity",ResourceLocationArgument.id())
          .then(Commands.argument("scope",ResourceLocationArgument.id()).executes(c->{
            var s=c.getSource().getServer();var scope=ResourceLocationArgument.getId(c,"scope");
            if(!DivineWorldRules.knownScope(s,scope))return 0;
            var result=DivineWorldRules.population(s,ResourceLocationArgument.getId(c,"entity"),scope);
            c.getSource().sendSuccess(()->Component.literal(result.map(PopulationRule::preview).orElse("该范围没有有效的种群规则。")),false);
            return 1;
          }))));
        var vote=Commands.literal("vote");
        for(var pick:Vote.values())vote.then(Commands.literal(pick.name().toLowerCase(Locale.ROOT)).executes(c->{
            var p=c.getSource().getPlayerOrException();var s=p.getServer();
            var laws=get(s);var b=laws.active;
            var m=DivineMeeting.get(s);
            if(b==null||m.due!=b.meeting||DivineMeeting.clock(s)>=b.until)return 0;
            var who=b.electorate.get(p.getUUID());
            if(who==null||!who.player||!actualElector(s,m,who)||!b.vote(who.proxy,pick)){
                c.getSource().sendFailure(Component.literal("本轮只能由实际在席的其他神明代理投一票。"));return 0;
            }
            laws.setDirty();return 1;
        }));
        root.then(vote);
        root.then(Commands.literal("list").executes(c->{
            var d=get(c.getSource().getServer());int size=d.laws.size();
            c.getSource().sendSuccess(()->Component.literal("已通过提案 "+size+" 条"),false);
            for(int i=Math.max(0,size-4);i<size;i++){var l=d.laws.get(i);c.getSource().sendSuccess(()->Component.literal(l.title+"（"+l.forVotes+"/"+l.entitled+(l.rule==null?"，仅记录":"，可执行规则")+"）"),false);}
            return 1;
        }));
        e.getDispatcher().register(root);
    }
    static DivineLawCouncil load(CompoundTag n,HolderLookup.Provider p){
        var d=new DivineLawCouncil();
        try{d.last=Outcome.valueOf(n.getString("Last"));}catch(IllegalArgumentException ignored){}
        d.closed=n.getLong("Closed");d.proposedSession=n.getLong("ProposedSession");
        d.playerProposalSession=n.getLong("PlayerProposalSession");
        for(var id:n.getList("PlayerProposed",Tag.TAG_INT_ARRAY))if(d.playerProposed.size()<DivineGallery.SPEAKER_RANKS)
            try{d.playerProposed.add(net.minecraft.nbt.NbtUtils.loadUUID(id));}catch(IllegalArgumentException ignored){}
        for(var raw:n.getList("NPCMotions",Tag.TAG_STRING))try{d.npcMotions.add(Motion.valueOf(raw.getAsString()));}catch(IllegalArgumentException ignored){}
        for(var raw:n.getList("Nominations",Tag.TAG_STRING))if(d.npcSuggested.size()<DivineGallery.SPEAKER_RANKS)d.npcSuggested.add(raw.getAsString());
        for(var raw:n.getList("Laws",Tag.TAG_COMPOUND)){
            if(d.laws.size()>=MAX_LAWS)break;
            var a=(CompoundTag)raw;if(!a.hasUUID("Id"))continue;
            String t=words(a.getString("Text"));int yes=a.getInt("Yes"),voters=a.getInt("Voters");
            if(!t.isEmpty()&&voters>0&&voters<=MAX_ELECTORS&&yes<=voters&&2L*yes>voters)
                d.laws.add(new Law(a.getUUID("Id"),t,a.getString("Deity"),yes,a.getInt("No"),a.getInt("Abstain"),voters,a.getLong("Time"),
                    PopulationRule.load(a.getCompound("Rule")),readTargets(a)));
        }
        if(n.contains("Active",Tag.TAG_COMPOUND)){
            var a=n.getCompound("Active");if(!a.hasUUID("Id")||!a.hasUUID("Proposer"))return d;
            var people=new ArrayList<Elector>();
            for(var raw:a.getList("Electors",Tag.TAG_COMPOUND)){
                var row=(CompoundTag)raw;
                if(people.size()<MAX_ELECTORS&&row.hasUUID("Proxy"))
                    people.add(new Elector(row.getString("God"),row.getUUID("Proxy"),row.getBoolean("Player"),row.getInt("Seat")));
            }
            try{
                var b=new Ballot(a.getUUID("Id"),a.getUUID("Proposer"),a.getString("Deity"),words(a.getString("Text")),Motion.valueOf(a.getString("Motion")),
                    a.getLong("Meeting"),a.getLong("Opened"),a.getLong("Until"),people);
                b.rule=PopulationRule.load(a.getCompound("Rule"));b.namedTargets=readTargets(a);
                if(a.contains("Rule")&&b.rule==null)return d;
                if(a.contains("Evidence",Tag.TAG_LIST)){
                    var facts=new HashMap<net.minecraft.resources.ResourceLocation,DivineLawReview.Evidence>();
                    for(var row:a.getList("Evidence",Tag.TAG_COMPOUND)){
                        var data=(CompoundTag)row;var key=net.minecraft.resources.ResourceLocation.tryParse(data.getString("Scope"));
                        if(key!=null&&facts.size()<256)facts.put(key,new DivineLawReview.Evidence(Math.max(0,data.getInt("Observed")),Math.max(0,data.getInt("Dense"))));
                    }
                    b.evidence=Map.copyOf(facts);
                }
                for(var v:a.getList("Votes",Tag.TAG_COMPOUND)){
                    var row=(CompoundTag)v;
                    if(row.hasUUID("VoteId"))try{b.vote(row.getUUID("VoteId"),Vote.valueOf(row.getString("Choice")));}catch(IllegalArgumentException ignored){}
                }
                if(!b.text.isEmpty()&&!b.electorate.isEmpty())d.active=b;
            }catch(IllegalArgumentException ignored){}
        }
        return d;
    }
    private static List<UUID> readTargets(CompoundTag a){
        var ids=new LinkedHashSet<UUID>();
        for(var raw:a.getList("Targets",Tag.TAG_INT_ARRAY)){
            if(ids.size()>=DivineProposalPolicy.PURGE_VISIBLE_LIMIT)break;
            try{ids.add(net.minecraft.nbt.NbtUtils.loadUUID(raw));}catch(IllegalArgumentException ignored){}
        }
        return List.copyOf(ids);
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
        n.putString("Last",last.name());n.putLong("Closed",closed);n.putLong("ProposedSession",proposedSession);
        n.putLong("PlayerProposalSession",playerProposalSession);
        var passedBy=new ListTag();playerProposed.forEach(x->passedBy.add(net.minecraft.nbt.NbtUtils.createUUID(x)));n.put("PlayerProposed",passedBy);
        var nominations=new ListTag();npcSuggested.forEach(x->nominations.add(StringTag.valueOf(x)));n.put("Nominations",nominations);
        var motions=new ListTag();npcMotions.forEach(m->motions.add(StringTag.valueOf(m.name())));n.put("NPCMotions",motions);
        var history=new ListTag();
        for(var l:laws){
            var a=new CompoundTag();a.putUUID("Id",l.id);a.putString("Text",l.title);a.putString("Deity",l.deity);
            a.putInt("Yes",l.forVotes);a.putInt("No",l.votesAgainst);a.putInt("Abstain",l.abstained);
            a.putInt("Voters",l.entitled);a.putLong("Time",l.decidedAt);
            if(l.rule!=null)a.put("Rule",l.rule.save());
            if(!l.purgeTargets.isEmpty()){var targets=new ListTag();l.purgeTargets.forEach(id->targets.add(net.minecraft.nbt.NbtUtils.createUUID(id)));a.put("Targets",targets);}
            history.add(a);
        }
        n.put("Laws",history);
        if(active!=null){
            var b=active;var a=new CompoundTag();a.putUUID("Id",b.id);a.putUUID("Proposer",b.proposer);a.putString("Deity",b.deity);a.putString("Text",b.text);
            a.putString("Motion",b.motion.name());if(b.rule!=null)a.put("Rule",b.rule.save());
            if(!b.namedTargets.isEmpty()){var targets=new ListTag();b.namedTargets.forEach(id->targets.add(net.minecraft.nbt.NbtUtils.createUUID(id)));a.put("Targets",targets);}
            a.putLong("Meeting",b.meeting);a.putLong("Opened",b.opened);a.putLong("Until",b.until);
            var people=new ListTag();
            for(var v:b.electorate.values()){
                var row=new CompoundTag();row.putString("God",v.deity);row.putUUID("Proxy",v.proxy);
                row.putBoolean("Player",v.player);row.putInt("Seat",v.seat);people.add(row);
            }
            var votes=new ListTag();
            b.votes.forEach((id,choice)->{var row=new CompoundTag();row.putUUID("VoteId",id);row.putString("Choice",choice.name());votes.add(row);});
            if(b.evidence!=null){
                var facts=new ListTag();
                b.evidence.forEach((dimension,ev)->{var row=new CompoundTag();row.putString("Scope",dimension.toString());
                    row.putInt("Observed",ev.observed());row.putInt("Dense",ev.densestChunk());facts.add(row);});
                a.put("Evidence",facts);
            }
            a.put("Electors",people);a.put("Votes",votes);n.put("Active",a);
        }
        return n;
    }
}

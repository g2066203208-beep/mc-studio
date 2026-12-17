package dev.realwalkers;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import static dev.realwalkers.DivineWorldRules.*;
import static dev.realwalkers.DivineWorldRules.PopulationMode.*;

public final class DivineWorldRulesTest {
    private static final ResourceLocation PIG=ResourceLocation.parse("minecraft:pig"), SHEEP=ResourceLocation.parse("minecraft:sheep"),
        WORLD=ResourceLocation.parse("minecraft:overworld"), HEAVEN=ResourceLocation.parse("angel_cloud_gate:heaven");
    static void check(boolean yes,String what){if(!yes)throw new AssertionError(what);}
    public static void main(String[] args){
        var index=new Index();
        var prevent=new PopulationRule(PIG,WORLD,PREVENT);
        var purge=new PopulationRule(PIG,ALL,PURGE);
        var restore=new PopulationRule(PIG,HEAVEN,RESTORE);
        index.append(prevent,0);
        check(index.blocks(PIG,WORLD,false)&&!index.blocks(PIG,WORLD,true),"prevent new, keep existing");
        check(!index.blocks(PIG,HEAVEN,false)&&!index.blocks(SHEEP,WORLD,false),"respect dimension and entity");
        var named=UUID.randomUUID();index.append(purge,1,List.of(named));
        check(index.blocks(PIG,WORLD,false)&&!index.blocks(PIG,WORLD,true)&&index.targeted(PIG,WORLD,named)&&!index.targeted(PIG,WORLD,UUID.randomUUID()),"purge touches only named existing and blocks future arrivals");
        index.append(restore,2);
        check(!index.blocks(PIG,HEAVEN,false)&&index.blocks(PIG,WORLD,false),"local repeal overrides global only in the chosen dimension");
        index.append(purge,3);
        check(index.blocks(PIG,HEAVEN,false),"later matching voted law wins");
        try{new PopulationRule(ResourceLocation.parse("minecraft:player"),ALL,PURGE);throw new AssertionError("unregistered type allowed");}
        catch(IllegalArgumentException expected){}
        var author=UUID.randomUUID(); var voter=UUID.randomUUID();
        var b=new DivineLawCouncil.Ballot(UUID.randomUUID(),author,"angel",prevent.preview(),DivineLawCouncil.Motion.CUSTOM,
            1234,1240,1840,List.of(new DivineLawCouncil.Elector("dragon",voter,true,1)));
        var d=new DivineLawCouncil();d.active=b;b.rule=prevent;
        check(d.laws.isEmpty(),"pending ballot has no world effect");
        check(b.vote(voter,DivineLawCouncil.Vote.YES)&&b.outcome(1245)==DivineLawCouncil.Outcome.PASSED,"strict majority required");
        d.laws.add(new DivineLawCouncil.Law(b.id,b.text,b.deity,1,0,0,1,1245,prevent));
        var read=DivineLawCouncil.load(d.save(new CompoundTag(),null),null);
        check(prevent.equals(read.laws.getFirst().rule())&&prevent.equals(read.active.rule),"typed effect survives NBT persist");
        check(PopulationRule.load(new CompoundTag())==null,"old prose deeds are not executable");
        var dense=new DivineLawReview.Evidence(28,25);
        check(DivineLawReview.decide(PREVENT,true,false,true,dense,false).vote()==DivineLawCouncil.Vote.YES,"real crowding supports the limited action");
        check(DivineLawReview.decide(PREVENT,true,true,false,dense,false).vote()==DivineLawCouncil.Vote.NO,"affected worker votes for livelihood");
        check(DivineLawReview.decide(PREVENT,false,false,true,dense,false).vote()==DivineLawCouncil.Vote.ABSTAIN,"out of scope abstains");
        check(!DivineProposalPolicy.classify(purge,java.util.Map.of(WORLD,dense),true).admissible(),"global irreversible cleanup rejected");
        var localPurge=new PopulationRule(PIG,WORLD,PURGE);
        check(!DivineProposalPolicy.classify(localPurge,java.util.Map.of(WORLD,new DivineLawReview.Evidence(50,25)),true).admissible(),"over-limit local cleanup rejected");
        check(DivineProposalPolicy.classify(prevent,java.util.Map.of(WORLD,dense),true).admissible(),"lower-impact alternative admitted");
        check(!DivineProposalPolicy.classify(prevent,java.util.Map.of(WORLD,dense),false).admissible(),"conflict/repeat rejected");

        System.out.println("DIVINE_WORLD_RULES_PASS spawn gate, loaded guidance, scope, priority, repeal, genuine ballot and persistence");
    }
}

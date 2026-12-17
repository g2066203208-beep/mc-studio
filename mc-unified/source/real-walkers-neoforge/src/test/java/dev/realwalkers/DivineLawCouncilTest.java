package dev.realwalkers;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import static dev.realwalkers.DivineLawCouncil.*;

public class DivineLawCouncilTest {
    static void check(boolean value){ if(!value)throw new AssertionError(); }
    public static void main(String[] args){
        var proposer=UUID.randomUUID();var floor=UUID.randomUUID();var gallery=UUID.randomUUID();
        var b=new Ballot(UUID.randomUUID(),proposer,"angel","验收提案",Motion.CUSTOM,1400,1500,2100,List.of(
            new Elector("angel",proposer,true,0),new Elector("dragon",floor,true,1),
            new Elector("gallery",gallery,false,8),new Elector("gallery",UUID.randomUUID(),true,9)));
        check(b.electorate.size()==2);
        check(!b.vote(proposer,Vote.YES));
        check(b.vote(floor,Vote.YES));
        check(!b.vote(floor,Vote.NO));
        check(b.outcome(2000)==Outcome.OPEN&&b.outcome(2100)==Outcome.REJECTED);
        var data=new DivineLawCouncil();data.active=b;
        var recovered=DivineLawCouncil.load(data.save(new CompoundTag(),null),null);
        check(recovered.active.count(Vote.YES)==1);
        check(recovered.active.vote(gallery,Vote.YES));
        check(recovered.active.outcome(2099)==Outcome.PASSED);
        check(words(" 测试\u202e标题\n ").equals("测试标题"));
        System.out.println("DIVINE_LAW_COUNCIL_PASS eligible floor and gallery, duplicate rejection, strict majority, persistence");
    }
}

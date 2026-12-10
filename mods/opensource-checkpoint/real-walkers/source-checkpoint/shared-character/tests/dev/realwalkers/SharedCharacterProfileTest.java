package dev.realwalkers;

public final class SharedCharacterProfileTest {
    public static void main(String[] args){
        for(int rank=1;rank<=6;rank++){
            var player=SharedCharacterProfile.playerAppearance(rank,false);
            var npc=SharedCharacterProfile.npcAppearance(rank,0);
            if(player!=npc||player.angelWings()!=rank||npc.undeadStage()!=0)throw new AssertionError("angel "+rank);
            var undead=SharedCharacterProfile.npcAppearance(0,rank);
            if(undead.angelWings()!=0||undead.undeadStage()!=rank)throw new AssertionError("undead "+rank);
        }
        if(SharedCharacterProfile.playerAppearance(0,true).angelWings()!=2)throw new AssertionError("angel fallback");
        if(SharedCharacterProfile.npcAppearance(-4,9).rank()!=0)throw new AssertionError("invalid fallback");
        System.out.println("Six shared angel ranks, six NPC undead ranks, both fallbacks passed");
    }
}

package dev.realwalkers;

import angelgate.Gate;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Actor-backed view: player and NPC consumers read real game state through one entry point. */
public final class SharedCharacterProfile {
    public enum Species { WANDERER, ANGEL, UNDEAD }
    public record State(Species species, int rank) {
        public State {
            if (species == null || (species == Species.WANDERER ? rank != 0 : rank < 1 || rank > 6))
                throw new IllegalArgumentException("Invalid character species/rank");
        }
        public int angelWings(){return species==Species.ANGEL ? rank : 0;}
        public int undeadStage(){return species==Species.UNDEAD ? rank : 0;}
    }
    private static final State WANDERER=new State(Species.WANDERER,0);
    private static final State[] ANGEL=table(Species.ANGEL), UNDEAD=table(Species.UNDEAD);
    private SharedCharacterProfile(){}
    private static State[] table(Species s){
        State[] rows=new State[7];
        rows[0]=WANDERER;
        for(int i=1;i<rows.length;i++)rows[i]=new State(s,i);
        return rows;
    }
    static State playerAppearance(int savedRank, boolean factionAngel) {
        return valid(savedRank) ? ANGEL[savedRank]
                : factionAngel ? ANGEL[2] : WANDERER;
    }
    static State npcAppearance(int angelRank,int undeadRank) {
        // Existing NPC faction data selects one species. Preserve old render priority for imported saves.
        return valid(undeadRank) ? UNDEAD[undeadRank]
                : valid(angelRank) ? ANGEL[angelRank] : WANDERER;
    }
    public static State read(LivingEntity actor) {
        if(actor instanceof Walker npc)return npcAppearance(npc.angelWings(),npc.undeadStage());
        if(actor instanceof Player player){
            int form=PlayerNightmareState.rank(player);
            if(form>=4&&form<=6)return UNDEAD[form];
            int rank=AngelPlayerRanks.rawRank(player);
            return playerAppearance(rank,!valid(rank)&&Gate.angel(player));
        }
        return WANDERER;
    }
    public static ItemStack equipment(LivingEntity actor,EquipmentSlot slot){return actor.getItemBySlot(slot);}
    public static double attribute(LivingEntity actor,Holder<Attribute> type){return actor.getAttributeValue(type);}
    private static boolean valid(int rank){return rank>=1&&rank<=6;}
}

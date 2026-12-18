package dev.realwalkers.encounter;

import dev.realwalkers.Walker;
import net.minecraft.server.level.ServerLevel;

/** Bridge to actual escort state; a restraint alone does not assign a navigation owner. */
public final class CityCustody {
    private CityCustody(){}
    public static boolean ownsMotion(Walker actor){
        return actor.level() instanceof ServerLevel l&&PrisonerEscort.isCaptive(l,actor.getUUID());
    }
    public static boolean blocksPrisonerActions(Walker actor){return ownsMotion(actor);}
}

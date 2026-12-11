package dev.cloudwindow;

import java.util.UUID;
import net.minecraft.world.phys.Vec3;

/** A short nonrenewable veto from recent native deck evidence, not a rider attach or transfer. */
final class DeckSeamContinuity {
    static final long MAX_TICKS=4;
    record Stamp(long tick,UUID hull,long apertureEpoch,Vec3 localFeet){
        Stamp{
            if(hull==null||!finite(localFeet)||tick<0)throw new IllegalArgumentException("invalid verified contact");
        }
    }
    static boolean veto(Stamp last,long now,UUID hull,long epoch,boolean liveOverlap,
                        boolean insideActiveOpening,Vec3 actualLocalFeet){
        if(last==null||now<last.tick||now-last.tick>MAX_TICKS||!last.hull.equals(hull)
            ||last.apertureEpoch!=epoch||!liveOverlap||!insideActiveOpening||!finite(actualLocalFeet))return false;
        var feet=actualLocalFeet.subtract(last.localFeet);
        return feet.x*feet.x+feet.z*feet.z<=1.75*1.75&&feet.y>=-.35&&feet.y<=1.65;
    }
    private static boolean finite(Vec3 p){
        return p!=null&&Double.isFinite(p.x)&&Double.isFinite(p.y)&&Double.isFinite(p.z);
    }
    private DeckSeamContinuity(){}
}

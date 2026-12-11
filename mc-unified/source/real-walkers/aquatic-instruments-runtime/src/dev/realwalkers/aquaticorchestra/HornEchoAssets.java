package dev.realwalkers.aquaticorchestra;

import java.util.function.IntPredicate;

/** Preflight all playable recordings before starting the score clock. */
final class HornEchoAssets {
    private HornEchoAssets() {}
    static int firstUnavailable(IntPredicate available) {
        for(int midi=HornEchoGuide.LOW;midi<=HornEchoGuide.HIGH;midi++)
            if(!available.test(midi))return midi;
        return -1;
    }
}

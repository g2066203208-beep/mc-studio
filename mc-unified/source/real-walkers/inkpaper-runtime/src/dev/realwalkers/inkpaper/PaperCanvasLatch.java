package dev.realwalkers.inkpaper;

/** Ten uninterrupted game ticks (half a second at normal tick rate). Tap crouches never summon. */
final class PaperCanvasLatch {
    static final int HOLD_TICKS=10;
    private int held;
    boolean tick(boolean dualGripAndCrouched){
        held=dualGripAndCrouched?Math.min(HOLD_TICKS,held+1):0;
        return held==HOLD_TICKS;
    }
}

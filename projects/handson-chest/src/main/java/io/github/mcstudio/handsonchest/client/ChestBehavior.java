package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import io.github.mcstudio.handsonchest.ChestStation;
import net.minecraft.util.Mth;

/** All clients animate from the same server control, including non-interacting watchers. */
final class ChestBehavior implements StationBehavior {
    private float openness;
    private float closedHold;
    @Override public boolean holdsBlock(StationView view) { return openness > 0F || closedHold > 0F; }
    @Override public void frame(StationView view, float dt) {
        boolean open = view.isInUse() && view.state().getControl(ChestStation.OPEN) > 0.5F;
        openness = Mth.clamp(openness + (open ? dt : -dt) / 0.38F, 0F, 1F);
        // Keep the fully closed replacement present briefly so the native renderer
        // cannot take over while the lid is still moving.
        if (openness > 0F) closedHold = 0.15F;
        else closedHold = Math.max(0F, closedHold - dt);
        float eased = openness * openness * (3F - 2F * openness);
        boolean shown = view.isBlockHidden();
        view.node("body").ifPresent(n -> n.setVisible(shown));
        view.node("lid").ifPresent(n -> { n.setVisible(shown); n.rotateTo(90F * eased,0F,0F,0F); });
        view.setPlacingVisible(shown && openness > 0.15F);
        view.setPlacingReachable(view.isFocused() && openness > 0.8F && open);
    }
}

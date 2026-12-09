package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import io.github.mcstudio.handsonchest.ChestStation;
import net.minecraft.util.Mth;

/** All clients animate from the same server control, including non-interacting watchers. */
final class ChestBehavior implements StationBehavior {
    private float openness;
    @Override public void onOpen(StationView view) { ChestInventory.reset(); }
    @Override public void onClose(StationView view) { ChestInventory.reset(); }
    @Override public boolean onKey(StationView view, int key, int scan, int mods) { return ChestInventory.key(key); }
    @Override public boolean holdsBlock(StationView view) { return openness > 0F; }
    @Override public void frame(StationView view, float dt) {
        if (view.isFocused()) ChestInventory.frame();
        boolean open = view.isInUse() && view.state().getControl(ChestStation.OPEN) > 0.5F;
        openness = Mth.clamp(openness + (open ? dt : -dt) / 0.32F, 0F, 1F);
        float eased = openness * openness * (3F - 2F * openness);
        boolean shown = view.isBlockHidden();
        view.node("body").ifPresent(n -> n.setVisible(shown));
        view.node("lid").ifPresent(n -> { n.setVisible(shown); n.rotateTo(90F * eased,0F,0F,0F); });
        view.setPlacingVisible(shown && openness > 0.05F);
        view.setPlacingReachable(view.isFocused() && openness > 0.8F && open);
    }
}

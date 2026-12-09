package io.github.mcstudio.handsonchest.mixin;

import java.util.List;
import com.pockyl.diegesis.api.client.DiegesisClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.pockyl.diegesis.impl.client.ClientStation;
import io.github.mcstudio.handsonchest.ChestStation;
import io.github.mcstudio.handsonchest.client.ChestInventory;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scoped to our station. Remove both drawing AND hit targets of the permanent extra slots.
 *  Pinned Diegesis beta.22 internal hook; recheck on dependency updates. */
@Mixin(targets = "com.pockyl.diegesis.impl.client.focus.HotbarLayout", remap = false)
abstract class ChestHotbarMixin {
    @Shadow @Final private static List<Integer> UPPER;
    @Inject(method = "update", at = @At("TAIL"), remap = false)
    private static void mcstudio$onlyHotbar(ClientStation station, Inventory inventory, int rows, CallbackInfo ci) {
        if (!station.type().id().equals(ChestStation.ID)) return;
        UPPER.clear();
        if (ChestInventory.expanded()) {
            for (int slot = 9; slot < Inventory.INVENTORY_SIZE; slot++) UPPER.add(slot);
        }
    }
    // The vanilla player inventory texture supplies the panel and its real 18px slot backgrounds.
    // No generated lookalike sprites. The active resource pack is used automatically.
    @Unique private static final ResourceLocation mcstudio$INVENTORY =
        ResourceLocation.withDefaultNamespace("textures/gui/container/inventory.png");
    @Unique private static final int mcstudio$PANEL_W = 176;
    @Unique private static final int mcstudio$PANEL_H = 72;
    @Unique private static int mcstudio$width() { return Minecraft.getInstance().getWindow().getGuiScaledWidth(); }
    @Unique private static int mcstudio$height() { return Minecraft.getInstance().getWindow().getGuiScaledHeight(); }
    @Unique private static int mcstudio$left() { return (mcstudio$width() - mcstudio$PANEL_W) / 2; }
    @Unique private static int mcstudio$top() { return mcstudio$height() - 22 - 4 - mcstudio$PANEL_H; }
    @Unique private static boolean mcstudio$ours(ClientStation station) {
        return station != null && station.type().id().equals(ChestStation.ID);
    }
    @Unique private static boolean mcstudio$over(double x, double y) {
        return ChestInventory.expanded() && x >= mcstudio$left() && x < mcstudio$left()+mcstudio$PANEL_W
            && y >= mcstudio$top() && y < mcstudio$top()+mcstudio$PANEL_H;
    }

    @Inject(method="render",at=@At("HEAD"),remap=false)
    private static void mcstudio$panel(GuiGraphics gui, Font font, ClientStation station, Inventory inventory,
            int hoveredSlot,int mouseX,int mouseY,CallbackInfo ci) {
        if (!mcstudio$ours(station) || !ChestInventory.expanded()) return;
        int x=mcstudio$left(), y=mcstudio$top();
        gui.blit(mcstudio$INVENTORY,x,y,0,0,176,4);
        gui.blit(mcstudio$INVENTORY,x,y+4,0,75,176,64);
        gui.blit(mcstudio$INVENTORY,x,y+68,0,162,176,4);
    }

    @Inject(method="square",at=@At("HEAD"),cancellable=true,remap=false)
    private static void mcstudio$noCustomSquares(GuiGraphics gui,int[] at,CallbackInfo ci) {
        if (DiegesisClient.focusedStation().map(view -> view.type().id().equals(ChestStation.ID)).orElse(false))
            ci.cancel();
    }

    @Inject(method="center",at=@At("HEAD"),cancellable=true,remap=false)
    private static void mcstudio$center(ClientStation station,Inventory inventory,int slot,CallbackInfoReturnable<int[]> cir) {
        if (!mcstudio$ours(station) || slot < 9 || slot >= 36) return;
        if (!ChestInventory.expanded()) { cir.setReturnValue(null); return; }
        int index=slot-9;
        cir.setReturnValue(new int[]{mcstudio$left()+16+(index%9)*18,mcstudio$top()+21+(index/9)*18});
    }

    @Inject(method="slotAt",at=@At("HEAD"),cancellable=true,remap=false)
    private static void mcstudio$hit(ClientStation station,Inventory inventory,double x,double y,CallbackInfoReturnable<Integer> cir) {
        if (!mcstudio$ours(station) || y >= mcstudio$height()-22) return;
        if (!mcstudio$over(x,y)) { cir.setReturnValue(-1); return; }
        double sx=x-mcstudio$left()-7, sy=y-mcstudio$top()-12;
        if (sx >= 0 && sx < 162 && sy >= 0 && sy < 54)
            cir.setReturnValue(9+(int)(sy/18)*9+(int)(sx/18));
        else cir.setReturnValue(-2);
    }

    @Inject(method="contains",at=@At("HEAD"),cancellable=true,remap=false)
    private static void mcstudio$contains(ClientStation station,Inventory inventory,double x,double y,CallbackInfoReturnable<Boolean> cir) {
        if (mcstudio$ours(station) && y < mcstudio$height()-22) cir.setReturnValue(mcstudio$over(x,y));
    }
}

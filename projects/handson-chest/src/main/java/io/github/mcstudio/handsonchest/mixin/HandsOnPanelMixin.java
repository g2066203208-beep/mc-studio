package io.github.mcstudio.handsonchest.mixin;

import com.pockyl.diegesis.api.client.ScreenOverlay;
import com.pockyl.diegesis.api.scene.InventoryDrawer;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.diegesis.impl.client.focus.FocusInput;
import com.pockyl.diegesis.impl.client.focus.FocusScreen;
import io.github.mcstudio.handsonchest.client.InventoryPlacement;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** One panel origin drives the upstream renderer, slot centers, hit testing and gain animations. */
@Mixin(value=FocusScreen.class,remap=false)
abstract class HandsOnPanelMixin {
    @Shadow private static int panelLeft;
    @Shadow private static int panelTop;
    @Shadow private static int panelWidth;
    @Shadow private static int panelHeight;
    @Shadow private static ScreenOverlay overlay;
    @Unique private boolean mcstudio$captured,mcstudio$dragging,mcstudio$didMove;
    @Unique private int mcstudio$offsetX,mcstudio$offsetY,mcstudio$dragX,mcstudio$dragY;
    @Unique private long mcstudio$lastTitle;
    @Unique private double mcstudio$lastX,mcstudio$lastY;
    @Unique private ClientStation mcstudio$owner;

    @Unique private static int mcstudio$width(){return Minecraft.getInstance().getWindow().getGuiScaledWidth();}
    @Unique private static int mcstudio$height(){return Minecraft.getInstance().getWindow().getGuiScaledHeight();}
    @Unique private static ClientStation mcstudio$station(){return FocusController.get().station();}
    @Unique private boolean mcstudio$allowed(){
        var s=mcstudio$station();
        return InventoryPlacement.supports(s)&&s.scene()!=null&&s.scene().definition().inventoryDrawer()
            .filter(d->d.alwaysOpen()&&!d.compact()&&!d.keepsHotbar()&&d.style()==InventoryDrawer.Style.PANEL).isPresent();
    }
    @Unique private void mcstudio$place(boolean drag){
        var s=mcstudio$station();
        var rect=InventoryPlacement.layout(s,overlay,mcstudio$width(),mcstudio$height(),panelWidth,panelHeight,
            FocusInput.get().isHandFree()&&!FocusInput.get().isBusy(),
            drag?mcstudio$dragX:null,drag?mcstudio$dragY:null);
        panelLeft=rect.x();panelTop=rect.y();
    }
    @Inject(method="layoutDrawer",at=@At("TAIL"),remap=false)
    private void mcstudio$layout(InventoryDrawer drawer,float out,CallbackInfo ci){
        if(!mcstudio$allowed())return;
        if(mcstudio$owner!=mcstudio$station()){
            mcstudio$owner=mcstudio$station();mcstudio$dragging=false;mcstudio$captured=false;mcstudio$lastTitle=0;
        }
        if(out<0.97F||FocusController.get().isExiting())return;
        mcstudio$place(mcstudio$dragging);
    }
    @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true,remap=false)
    private void mcstudio$title(double x,double y,int button,CallbackInfoReturnable<Boolean> cir){
        if(button!=0||!mcstudio$allowed()||!FocusController.get().isInteractive()
            ||!FocusInput.get().isHandFree()||FocusInput.get().isBusy())return;
        if(overlay!=null&&(!overlay.beside()||overlay.contains(x,y)))return;
        if(x<panelLeft+3||x>=panelLeft+panelWidth-3||y<panelTop+3||y>=panelTop+16)return;
        mcstudio$captured=true;mcstudio$didMove=false;
        long now=System.nanoTime();
        if(now-mcstudio$lastTitle<350_000_000L&&Math.abs(x-mcstudio$lastX)<5&&Math.abs(y-mcstudio$lastY)<5){
            InventoryPlacement.forget(mcstudio$station());mcstudio$lastTitle=0;mcstudio$dragging=false;
            mcstudio$place(false);
        }else{
            mcstudio$dragging=true;mcstudio$lastTitle=now;mcstudio$lastX=x;mcstudio$lastY=y;
            mcstudio$offsetX=(int)Math.round(x-panelLeft);mcstudio$offsetY=(int)Math.round(y-panelTop);
            mcstudio$dragX=panelLeft;mcstudio$dragY=panelTop;
        }
        cir.setReturnValue(true);
    }
    @Inject(method="mouseDragged",at=@At("HEAD"),cancellable=true,remap=false)
    private void mcstudio$drag(double x,double y,int button,double dx,double dy,CallbackInfoReturnable<Boolean> cir){
        if(!mcstudio$captured||button!=0)return;
        if(mcstudio$dragging&&mcstudio$allowed()){
            mcstudio$dragX=(int)Math.round(x)-mcstudio$offsetX;
            mcstudio$dragY=(int)Math.round(y)-mcstudio$offsetY;
            if(Math.abs(x-mcstudio$lastX)>3||Math.abs(y-mcstudio$lastY)>3)mcstudio$didMove=true;
            mcstudio$place(true);
        }
        cir.setReturnValue(true);
    }
    @Inject(method="mouseReleased",at=@At("HEAD"),cancellable=true,remap=false)
    private void mcstudio$release(double x,double y,int button,CallbackInfoReturnable<Boolean> cir){
        if(!mcstudio$captured||button!=0)return;
        if(mcstudio$dragging&&mcstudio$didMove&&mcstudio$allowed()){
            InventoryPlacement.remember(mcstudio$station(),mcstudio$width(),mcstudio$height(),
                new InventoryPlacement.Rect(panelLeft,panelTop,panelWidth,panelHeight));
            mcstudio$lastTitle=0;
        }
        mcstudio$dragging=false;mcstudio$captured=false;cir.setReturnValue(true);
    }
    @Inject(method="removed",at=@At("HEAD"),remap=false)
    private void mcstudio$removed(CallbackInfo ci){
        mcstudio$owner=null;mcstudio$captured=false;mcstudio$dragging=false;InventoryPlacement.reset();
    }
}

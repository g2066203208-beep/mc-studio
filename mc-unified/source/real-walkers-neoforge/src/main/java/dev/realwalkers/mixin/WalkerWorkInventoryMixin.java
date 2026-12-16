package dev.realwalkers.mixin;

import dev.realwalkers.Walker;
import dev.realwalkers.work.WorkerInventory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=Walker.class,remap=false)
abstract class WalkerWorkInventoryMixin implements WorkerInventory {
    @Unique private SimpleContainer realwalkers$workPack;
    @Override public SimpleContainer realwalkersWorkInventory() {
        if(realwalkers$workPack==null)realwalkers$workPack=new SimpleContainer(36);
        return realwalkers$workPack;
    }
    @Inject(method="addAdditionalSaveData",at=@At("TAIL"),require=1)
    private void realwalkers$saveWorkPack(CompoundTag tag,CallbackInfo ignored){
        if(realwalkers$workPack!=null&&!realwalkers$workPack.isEmpty()){
            CompoundTag pack=new CompoundTag();
            ContainerHelper.saveAllItems(pack,realwalkers$workPack.getItems(),((Walker)(Object)(Object)this).registryAccess());
            tag.put("RealWalkersWorkPack",pack);
        }
    }
    @Inject(method="readAdditionalSaveData",at=@At("TAIL"),require=1)
    private void realwalkers$loadWorkPack(CompoundTag tag,CallbackInfo ignored){
        if(realwalkers$workPack!=null)realwalkers$workPack.clearContent();
        if(tag.contains("RealWalkersWorkPack",CompoundTag.TAG_COMPOUND))
            ContainerHelper.loadAllItems(tag.getCompound("RealWalkersWorkPack"),realwalkersWorkInventory().getItems(),((Walker)(Object)(Object)this).registryAccess());
    }
}

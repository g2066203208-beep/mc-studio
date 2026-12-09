package io.github.mcstudio.handsonchest.mixin;

import com.pockyl.diegesis.api.state.StationHost;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.state.SlotStorage;
import io.github.mcstudio.handsonchest.NativeStations;
import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

@Pseudo
@Mixin(targets="com.github.ysbbbbbb.kaleidoscopecookery.blockentity.kitchen.BambooTrayBlockEntity",remap=false)
abstract class BambooTrayStateMixin implements StationHost {
    @Unique private StationState mcstudio$station;
    @Override public StationState stationState(){
        if(mcstudio$station==null){
            WorldlyContainer tray=(WorldlyContainer)(Object)this;
            mcstudio$station=new StationState(NativeStations.TRAY);
            mcstudio$station.bindSlots(NativeStations.STORAGE,new SlotStorage(){
                public int size(){return 4;}
                public ItemStack get(int i){return tray.getItem(i);}
                public void set(int i,ItemStack stack){tray.setItem(i,stack);tray.setChanged();}
                public boolean mayPlace(int i,ItemStack stack){return tray.canPlaceItem(i,stack)&&tray.canPlaceItemThroughFace(i,stack,Direction.UP);}
                public int limit(int i,ItemStack stack){return Math.min(tray.getMaxStackSize(),stack.getMaxStackSize());}
            });
        }
        return mcstudio$station;
    }
}

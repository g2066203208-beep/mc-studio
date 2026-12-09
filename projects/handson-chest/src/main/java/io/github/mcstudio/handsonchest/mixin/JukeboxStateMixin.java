package io.github.mcstudio.handsonchest.mixin;
import com.pockyl.diegesis.api.state.StationHost;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.state.SlotStorage;
import io.github.mcstudio.handsonchest.NativeStations;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
@Mixin(JukeboxBlockEntity.class)
abstract class JukeboxStateMixin implements StationHost {
    @Unique private StationState mcstudio$station;
    @Override public StationState stationState(){
        if(mcstudio$station==null){
            var jukebox=(JukeboxBlockEntity)(Object)this;
            mcstudio$station=new StationState(NativeStations.JUKEBOX);
            mcstudio$station.bindSlots(NativeStations.STORAGE,new SlotStorage(){
                public int size(){return 1;}
                public ItemStack get(int i){return jukebox.getTheItem();}
                public void set(int i,ItemStack stack){jukebox.setTheItem(stack);jukebox.setChanged();}
                public boolean mayPlace(int i,ItemStack stack){return stack.has(DataComponents.JUKEBOX_PLAYABLE);}
                public int limit(int i,ItemStack stack){return 1;}
            });
        }
        return mcstudio$station;
    }
}

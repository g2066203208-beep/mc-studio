package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.event.SceneEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Actual world block and its upstream renderer are left intact. No artificial
 * food models cover the original contents. The actions use physical work areas. */
public final class CookeryApplianceBehavior implements StationBehavior {
    @Override public boolean onItemClick(StationView v,String node,ItemStack stack,int button,boolean shift){
        if(!"mouth".equals(node)&&!"lid".equals(node))return false;
        v.sendAction("use",new CompoundTag());return true;
    }
    @Override public void onEvent(StationView v,SceneEvent event){
        if(event instanceof SceneEvent.Click c){
            String action=switch(c.node()){
                case "lid"->"lid";
                case "take"->"take";
                case "mouth"->c.button()==1?"back":"take";
                default->"";
            };
            if(!action.isEmpty())v.sendAction(action,new CompoundTag());
        }
    }
}

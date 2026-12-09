package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.event.SceneEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Actual world block and its upstream renderer are left intact. No artificial
 * food models cover the original contents. The actions use physical work areas. */
public final class CookeryApplianceBehavior implements StationBehavior {
    @Override public boolean onItemClick(StationView v,String node,ItemStack stack,int button,boolean shift){
        if(!"mouth".equals(node)&&!"lid".equals(node))return false;
        v.sendAction("use",new CompoundTag());return true;
    }
    @Override public void frame(StationView v,float dt){
        var state=v.level().getBlockState(v.pos());
        String block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if(!block.equals("kaleidoscope_cookery:steamer")&&!block.equals("kaleidoscope_cookery:stockpot"))return;
        boolean closed=false,half=true;
        for(var property:state.getProperties())if(property instanceof BooleanProperty b){
            if(b.getName().equals("has_lid"))closed=state.getValue(b);
            if(b.getName().equals("half"))half=state.getValue(b);
        }
        final boolean lid=closed;
        v.node("mouth").ifPresent(n->n.setEnabled(!lid));
        v.node("take").ifPresent(n->n.setEnabled(!lid));
        v.node("lid").ifPresent(n->n.setEnabled(!lid));
        final float dy=block.endsWith(":steamer")&&!half?8:0;
        v.node("lid_handle").ifPresent(n->{n.moveTo(0,dy,0,0);n.setEnabled(lid);});
    }
    @Override public void onEvent(StationView v,SceneEvent event){
        if(event instanceof SceneEvent.Click c){
            String action=switch(c.node()){
                case "lid","lid_handle"->"lid";
                case "take"->"take";
                case "mouth"->c.button()==1?"back":"take";
                default->"";
            };
            if(!action.isEmpty())v.sendAction(action,new CompoundTag());
        }
    }
}

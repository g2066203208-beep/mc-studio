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
        if(v.type().id().getPath().equals("tavern_shaker")){
            if(!"mouth".equals(node)||v.state().getControl("lid_open")<.5F)return false;
            v.sendAction("use",new CompoundTag());return true;
        }
        if(!"mouth".equals(node)&&!"lid".equals(node))return false;
        v.sendAction("use",new CompoundTag());return true;
    }
    @Override public void frame(StationView v,float dt){
        var state=v.level().getBlockState(v.pos());
        String block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if(block.equals("kaleidoscope_tavern:shaker")){
            boolean open=v.state().getControl("lid_open")>.5F;
            var offset=ShakerLidPose.sample(v);
            boolean settled=Math.abs(offset.x()-(open?9:0))<.08F&&Math.abs(offset.y()-(open?-11:0))<.08F;
            v.node("shaker_lid").ifPresent(n->{
                n.moveTo(offset.x(),offset.y(),0,0);
                // The native entity renderer draws the real cap. This exact mask is only for its outline.
                n.setTint(0x00FFFFFF);
                n.setEnabled(settled);
                n.setOutlineSeenOnly(true);
                n.setOutlined(v.isFocused()&&settled&&n.isHovered()&&net.minecraft.client.Minecraft.getInstance().player!=null&&net.minecraft.client.Minecraft.getInstance().player.containerMenu.getCarried().isEmpty());
            });
            v.node("open_body").ifPresent(n->n.setVisible(v.isInUse()&&(Math.abs(offset.x())>.05F||Math.abs(offset.y())>.05F)));
            v.node("mouth").ifPresent(n->n.setEnabled(open&&settled));
            v.node("take").ifPresent(n->n.setEnabled(!open&&settled));
            return;
        }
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
                case "lid","lid_handle","shaker_lid"->"lid";
                case "take"->"take";
                case "mouth"->c.button()==1?"back":"take";
                default->"";
            };
            if(!action.isEmpty())v.sendAction(action,new CompoundTag());
        }
    }
}

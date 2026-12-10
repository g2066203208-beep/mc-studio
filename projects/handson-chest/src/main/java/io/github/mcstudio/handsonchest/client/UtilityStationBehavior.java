package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Visual;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Preserve upstream rotating meat, rack tools, shelf stacks and trash-can animations. */
final class UtilityStationBehavior implements StationBehavior {
    private static String action(String node){return node.startsWith("shelf_")?"shelf":node;}
    private static boolean valid(String node){return java.util.Set.of("left","right","shelf_top","shelf_bottom","lower","upper","discard","recover").contains(node);}
    @Override public boolean onItemClick(StationView v,String node,ItemStack stack,int button,boolean shift){
        if(!valid(node)||node.equals("recover"))return false;
        CompoundTag data=new CompoundTag();data.putBoolean("all",shift);
        v.sendAction(action(node),data);return true;
    }
    @Override public void onEvent(StationView v,SceneEvent e){
        if(e instanceof SceneEvent.Click c&&valid(c.node())&&!c.node().equals("discard")){
            CompoundTag data=new CompoundTag();data.putBoolean("all",c.button()==1);
            v.sendAction(action(c.node()),data);
        }
    }
    @Override public void frame(StationView v,float dt){
        // Outline the actual hanging item, never the entire wooden rack.
        if(!v.type().id().getPath().equals("cookery_kitchenware_racks"))return;
        var be=v.level().getBlockEntity(v.pos());if(be==null)return;
        for(String side:new String[]{"left","right"}){
            try{
                var stack=(ItemStack)be.getClass().getMethod(side.equals("left")?"getItemLeft":"getItemRight").invoke(be);
                v.node(side).ifPresent(n->{
                    if(!stack.isEmpty()){
                        n.setVisual(Visual.ofItem(stack.getItem()));n.setTint(0x00FFFFFF);
                        n.setOutlineSeenOnly(false);
                    }
                    n.setOutlined(v.isFocused()&&n.isHovered()&&!stack.isEmpty());
                });
            }catch(ReflectiveOperationException ignored){}
        }
    }
}

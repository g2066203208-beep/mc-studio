package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Visual;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.items.IItemHandler;

final class ServingBehavior implements StationBehavior {
    private boolean known;private float serial,age=10;
    @Override public void onSceneReady(StationView v){known=false;age=10;}
    @Override public boolean onItemClick(StationView v,String node,ItemStack stack,int button,boolean shift){
        if(!node.startsWith("slot_"))return false;
        v.sendAction(node,new CompoundTag());return true;
    }
    @Override public void onEvent(StationView v,SceneEvent event){
        if(event instanceof SceneEvent.Click c&&c.node().startsWith("slot_")&&c.button()==0)
            v.sendAction(c.node(),new CompoundTag());
    }
    @Override public void frame(StationView v,float dt){
        String type=v.type().id().getPath();
        if(type.equals("cookery_teacup")||type.equals("tavern_cocktail_glass")){
            boolean cocktail=type.equals("tavern_cocktail_glass");
            float next=v.state().getControl("pour_serial");
            if(known&&next!=serial)age=0;
            known=true;serial=next;age+=Math.min(.08F,Math.max(0,dt));
            float t=Math.min(1,age/1.05F),arc=(float)Math.sin(Math.PI*t);
            v.node("slot_0").ifPresent(n->n.setEnabled(t>=1));
            v.node("pouring_pot").ifPresent(n->{
                n.setVisible(t<1);
                if(t>=1)return;
                var item=BuiltInRegistries.ITEM.get(cocktail?ResourceLocation.fromNamespaceAndPath("kaleidoscope_tavern","shaker"):ResourceLocation.fromNamespaceAndPath("kaleidoscope_cookery","teapot"));
                n.setVisual(Visual.ofItem(item));n.moveTo(-3*(1-arc),2*arc,0,0);n.rotateTo(0,0,-(cocktail?105:58)*arc,0);
            });
            v.node("pouring_stream").ifPresent(n->n.setVisible(t>.26F&&t<.72F));
            return;
        }
        var be=v.level().getBlockEntity(v.pos());if(be==null)return;
        try{
            int slots=type.equals("tavern_bar_cabinet")?2:0;
            IItemHandler handler=null;
            if(slots==0&&be.getClass().getMethod("getItems").invoke(be) instanceof IItemHandler h){handler=h;slots=h.getSlots();}
            for(int i=0;i<slots;i++){
                ItemStack stack=handler!=null?handler.getStackInSlot(i):(ItemStack)be.getClass().getMethod(i==0?"getLeftItem":"getRightItem").invoke(be);
                v.node("slot_"+i).ifPresent(n->{
                    // Native renderer remains visible. The duplicate geometry is outline-only.
                    if(!stack.isEmpty()){
                        n.setVisual(stack.getItem() instanceof BlockItem b?Visual.ofBlock(b.getBlock().defaultBlockState()):Visual.ofItem(stack.getItem()));
                        n.setTint(0x00FFFFFF);n.setOutlineSeenOnly(false);
                    }
                    n.setOutlined(v.isFocused()&&n.isHovered()&&!stack.isEmpty());
                });
            }
        }catch(ReflectiveOperationException ignored){}
    }
}

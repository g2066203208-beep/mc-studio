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
    private int liquidBand=-1;
    private net.minecraft.world.level.block.state.BlockState previousGlass;
    private boolean previousShell;
    @Override public void onSceneReady(StationView v){known=false;age=10;liquidBand=-1;previousGlass=null;}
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
            if(cocktail){
                var state=v.level().getBlockState(v.pos());
                String id=BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                boolean signature=id.equals("kaleidoscope_tavern:signature_cocktail");
                boolean empty=id.equals("kaleidoscope_tavern:empty_glassware");
                boolean liquidSupported=net.neoforged.fml.ModList.get().isLoaded("handson_delight");
                boolean shell=empty||(signature&&liquidSupported&&t<1)||(!empty&&t<1);
                int color=0xC0D9A358;
                var be=v.level().getBlockEntity(v.pos());
                if(signature&&be!=null)try{
                    color=0xD0000000|(((Number)be.getClass().getMethod("getColor").invoke(be)).intValue()&0xFFFFFF);
                }catch(ReflectiveOperationException ignored){}
                final int actualColor=color;
                final float fraction=signature&&liquidSupported?net.minecraft.util.Mth.clamp((t-.25F)/.47F,0,1):0;
                v.node("slot_0").ifPresent(n->{
                    if(previousGlass!=state||previousShell!=shell){
                        if(shell)n.setVisual(Visual.ofModel(ResourceLocation.fromNamespaceAndPath("handson_chest","diegesis/cocktail/glass")).withAnchor(new org.joml.Vector3f(8,8,8)));
                        else {
                            var canonical=state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)?
                                state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,net.minecraft.core.Direction.NORTH):state;
                            n.setVisual(Visual.ofBlock(canonical).withAnchor(new org.joml.Vector3f(8,8,8)));
                        }
                        previousGlass=state;previousShell=shell;
                    }
                    n.setVisible(v.isBlockHidden());n.setEnabled(t>=1);
                    n.setOutlined(v.isFocused()&&t>=1&&n.isHovered());
                });
                v.node("cocktail_liquid").ifPresent(n->{
                    // During a pour use the same surface solver as Delight's pot.
                    // At rest switch back to the native finished glass, including straw and ice.
                    boolean active=v.isBlockHidden()&&shell&&fraction>.001F;
                    n.setVisible(active);
                    if(!active)return;
                    n.showLiquid(ResourceLocation.fromNamespaceAndPath("handson_delight","broth"),fraction);
                    n.setLiquidColor(actualColor);
                    if(t<.72F)n.ripple(8,8,.08F);
                });
                v.node("pouring_stream").ifPresent(n->n.setTint(actualColor));
                if(signature&&t<1&&v.isFocused()&&"1".equals(System.getenv("MCSTUDIO_UI_TEST"))){
                    int band=(int)(t*12);
                    if(liquidBand!=band){liquidBand=band;org.slf4j.LoggerFactory.getLogger("MCStudio/HandsOnAudit").info("MCSTUDIO_COCKTAIL_FILL {} {} {}",band,fraction,actualColor);}
                }else if(t>=1)liquidBand=-1;
            }else v.node("slot_0").ifPresent(n->n.setEnabled(t>=1));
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

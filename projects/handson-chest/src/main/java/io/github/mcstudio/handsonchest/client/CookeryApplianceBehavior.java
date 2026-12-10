package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.event.SceneEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Actual world block and its upstream renderer are left intact. No artificial
 * food models cover the original contents. The actions use physical work areas. */
public final class CookeryApplianceBehavior implements StationBehavior {
    private final StockpotStir stockpotStir=new StockpotStir();
    private final PressingTubMotion tubMotion=new PressingTubMotion();
    private boolean lidInitialized,previousLid;
    private float lidProgress, lidClock=10;
    private int lidBand=-1,teaBand=-1,teaLidBand=-1;
    private net.minecraft.world.level.block.state.BlockState drawnBody;
    @Override public void onSceneReady(StationView v){tubMotion.reset();stockpotStir.reset();lidInitialized=false;drawnBody=null;lidClock=10;lidBand=-1;}
    @Override public boolean holdsBlock(StationView v){return lidClock<.72F;}
    private static float smooth(float t){t=net.minecraft.util.Mth.clamp(t,0,1);return t*t*(3-2*t);}
    @Override public boolean onItemClick(StationView v,String node,ItemStack stack,int button,boolean shift){
        if(v.type().id().getPath().equals("cookery_teapot")){
            if(!"mouth".equals(node))return false;
            v.sendAction("use",new CompoundTag());return true;
        }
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
        if(block.equals("kaleidoscope_tavern:pressing_tub")){tubMotion.frame(v,dt);return;}
        if(block.equals("kaleidoscope_cookery:teapot")){
            var m=TeapotTransferPose.sample(v);
            if(m.phase()>=1)teaBand=-1;
            else if(v.isFocused()&&"1".equals(System.getenv("MCSTUDIO_UI_TEST"))){
                int band=(int)(m.phase()*10);
                if(band!=teaBand){teaBand=band;org.slf4j.LoggerFactory.getLogger("MCStudio/HandsOnAudit").info("MCSTUDIO_TEA_TRANSFER {} {} {}",m.kind(),band,m.arc());}
            }
            var lid=TeapotLidPose.sample(v);
            boolean open=v.state().getControl("lid_open")>.5F;
            boolean settled=open?lid.phase()>=.999F:lid.phase()<=.001F;
            boolean show=lid.phase()>.001F;
            v.node("tea_body").ifPresent(n->n.setVisible(show));
            v.node("tea_handle").ifPresent(n->{n.setVisible(show);n.rotateTo(lid.handle(),0,0,0);});
            v.node("teapot_lid").ifPresent(n->{
                n.moveTo(0,lid.y(),lid.z(),0);
                n.setTint(show?0xFFFFFFFF:0x00FFFFFF);
                n.setEnabled(settled&&m.phase()>=1);
                n.setOutlineSeenOnly(false);
                n.setOutlined(v.isFocused()&&settled&&n.isHovered()&&com.pockyl.diegesis.impl.client.focus.FocusInput.get().carried()==null);
            });
            var be=v.level().getBlockEntity(v.pos());
            boolean water=false;
            ItemStack input=ItemStack.EMPTY;
            try{if(be!=null){
                water=be.getClass().getMethod("getTeaFluidId").invoke(be).toString().equals("minecraft:water");
                if(be.getClass().getMethod("getInput").invoke(be) instanceof ItemStack stack)input=stack;
            }}catch(ReflectiveOperationException ignored){}
            if(v.isFocused()&&"1".equals(System.getenv("MCSTUDIO_UI_TEST"))){
                int band=(int)(lid.phase()*16);
                if(band!=teaLidBand){
                    teaLidBand=band;
                    org.slf4j.LoggerFactory.getLogger("MCStudio/HandsOnAudit").info("MCSTUDIO_TEAPOT_LID {} {} {} {}",band,lid.y(),lid.z(),lid.handle());
                }
            }
            // Grow the surface from the bottom during the confirmed fill; do not
            // instantly display a full vessel before the visible stream arrives.
            final float fill=m.kind()==1&&m.phase()<1?smooth((m.phase()-.25F)/.48F):1;
            final boolean showWater=show&&water&&fill>.02F;
            final ItemStack leaf=input;
            v.node("tea_water").ifPresent(n->{n.setVisible(showWater);n.moveTo(0,-3.35F*(1-fill),0,0);});
            v.node("tea_leaf").ifPresent(n->{
                n.setVisible(show&&!leaf.isEmpty());
                if(show&&!leaf.isEmpty())n.setVisual(com.pockyl.diegesis.api.scene.Visual.ofItem(leaf.getItem()));
                n.rotateTo(90,0,0,0);
            });
            v.node("mouth").ifPresent(n->n.setEnabled(settled&&m.phase()>=1));
            v.node("take").ifPresent(n->n.setEnabled(!open&&settled&&m.phase()>=1));
            final boolean flow=m.phase()>.27F&&m.phase()<.72F;
            v.node("tea_stream_in").ifPresent(n->n.setVisible(flow&&m.kind()==1&&show));
            v.node("tea_stream_out").ifPresent(n->n.setVisible(flow&&m.kind()==2&&!show));
            v.node("transfer_bucket").ifPresent(n->{
                boolean moving=m.kind()!=0&&m.phase()<1;
                n.setVisible(moving);
                if(!moving)return;
                n.setVisual(com.pockyl.diegesis.api.scene.Visual.ofItem(m.kind()==1&&m.phase()<.5F?net.minecraft.world.item.Items.WATER_BUCKET:net.minecraft.world.item.Items.BUCKET));
                n.moveTo(m.kind()==1?4*(1-m.arc()):9.5F,m.kind()==1?2*m.arc():-14,0,0);
                n.rotateTo(0,0,m.kind()==1?75*m.arc():0,0);
            });
            return;
        }
        if(block.equals("kaleidoscope_tavern:barrel")){
            float angle=BarrelLidPose.angle(v);
            float rad=angle*net.minecraft.util.Mth.DEG_TO_RAD;
            boolean settled=angle<.05F||angle>107.45F;
            v.node("lid").ifPresent(n->{
                n.setTint(0x00FFFFFF);
                n.moveTo(0,8*(float)Math.sin(rad),8*((float)Math.cos(rad)-1),0);
                n.rotateTo(-angle,0,0,0);
                n.setEnabled(settled);
                n.setOutlineSeenOnly(false);
                n.setOutlined(v.isFocused()&&settled&&n.isHovered()&&com.pockyl.diegesis.impl.client.focus.FocusInput.get().carried()==null);
            });
            v.node("mouth").ifPresent(n->n.setEnabled(angle>107.45F));
            return;
        }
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
                n.setOutlined(v.isFocused()&&settled&&n.isHovered()&&com.pockyl.diegesis.impl.client.focus.FocusInput.get().carried()==null);
            });
            v.node("open_body").ifPresent(n->n.setVisible(v.isInUse()&&(Math.abs(offset.x())>.05F||Math.abs(offset.y())>.05F)));
            v.node("mouth").ifPresent(n->n.setEnabled(open&&settled));
            v.node("take").ifPresent(n->n.setEnabled(!open&&settled));
            return;
        }
        if(!block.equals("kaleidoscope_cookery:steamer")&&!block.equals("kaleidoscope_cookery:stockpot")&&!block.equals("kaleidoscope_cookery:enamel_basin"))return;
        boolean closed=false,half=true;
        for(var property:state.getProperties())if(property instanceof BooleanProperty b){
            if(b.getName().equals("has_lid"))closed=state.getValue(b);
            if(b.getName().equals("half"))half=state.getValue(b);
        }
        final boolean lid=closed, bamboo=block.endsWith(":steamer"), basin=block.endsWith(":enamel_basin");
        if(!lidInitialized){lidInitialized=true;previousLid=lid;lidProgress=lid?0:1;}
        if(previousLid!=lid){previousLid=lid;lidClock=0;lidBand=-1;}
        lidClock+=Math.max(0,dt);
        float delta=Math.min(.08F,Math.max(0,dt))/.65F;
        lidProgress=net.minecraft.util.Mth.clamp(lidProgress+(lid?-delta:delta),0,1);
        final float phase=lidProgress;
        final boolean settled=lid?phase<=.001F:phase>=.999F;
        final float dy=bamboo&&!half?8:0;
        final float dx=(basin?12:17)*smooth((phase-.20F)/.52F);
        // Lift before clearing the rim, then lower at the side. Stockpot's
        // actual lid belongs to the player when open, so its visual disappears there.
        final float lift=4*smooth(phase/.20F)-(bamboo?11+dy:basin?9:4)*smooth((phase-.72F)/.28F);
        var body=state;
        for(var p:state.getProperties())if(p instanceof BooleanProperty b&&b.getName().equals("has_lid"))body=body.setValue(b,false);
        if(body.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING))
            body=body.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,net.minecraft.core.Direction.NORTH);
        final var canonical=body;
        v.node("vessel_body").ifPresent(n->{
            if(drawnBody!=canonical){n.setVisual(com.pockyl.diegesis.api.scene.Visual.ofBlock(canonical));drawnBody=canonical;}
            n.setVisible(v.isBlockHidden());
        });
        if(block.endsWith(":stockpot"))stockpotStir.frame(v,dt,v.isBlockHidden()&&!lid&&settled);
        final boolean handleAvailable=v.isBlockHidden()&&settled&&(lid||bamboo||basin);
        v.node("mouth").ifPresent(n->n.setEnabled(!lid&&settled));
        v.node("take").ifPresent(n->n.setEnabled(!lid&&settled));
        v.node("lid").ifPresent(n->n.setEnabled(!lid&&settled));
        v.node("lid_handle").ifPresent(n->{n.moveTo(dx,dy+lift,0,0);n.setEnabled(handleAvailable);});
        v.node("moving_lid").ifPresent(n->{
            n.moveTo(dx,dy+lift,0,0);
            n.setVisible(v.isBlockHidden()&&(bamboo||basin||lid||phase<.999F));
            n.setOutlineSeenOnly(true);
            n.setOutlined(handleAvailable&&v.isFocused()&&com.pockyl.diegesis.impl.client.focus.FocusInput.get().carried()==null
                &&v.node("lid_handle").map(NodeView::isHovered).orElse(false));
        });
        if(lidClock<.72F&&"1".equals(System.getenv("MCSTUDIO_UI_TEST"))&&v.isFocused()){
            int band=(int)(lidClock*12);
            if(band!=lidBand){lidBand=band;org.slf4j.LoggerFactory.getLogger("MCStudio/HandsOnAudit").info("MCSTUDIO_VESSEL_LID {} {} {} {}",block,phase,dx,lift);}
        }
    }
    @Override public void onEvent(StationView v,SceneEvent event){
        if(v.type().id().getPath().equals("cookery_stockpot"))stockpotStir.event(v,event);
        if(event instanceof SceneEvent.Click c){
            String action=switch(c.node()){
                case "lid","lid_handle","shaker_lid","teapot_lid"->"lid";
                case "take"->"take";
                case "mouth"->c.button()==1?"back":"take";
                default->"";
            };
            if(!action.isEmpty())v.sendAction(action,new CompoundTag());
        }
    }
}

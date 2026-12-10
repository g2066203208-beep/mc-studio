package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.event.SceneEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Split native geometry: the fixed spout never rotates. Only its four-pixel
 * valve turns on the original Y pivot. Server block state owns extraction. */
public final class TavernTapBehavior implements StationBehavior {
    private float angle,preview,startX,startZ,travel,clock,lastAction=-10;
    private boolean dragging,startedOpen,initialized;
    private static boolean open(StationView v){
        var state=v.level().getBlockState(v.pos());
        return state.hasProperty(BlockStateProperties.OPEN)&&state.getValue(BlockStateProperties.OPEN);
    }
    @Override public void onSceneReady(StationView v){initialized=false;dragging=false;clock=0;lastAction=-10;}
    @Override public boolean holdsBlock(StationView v){return dragging||initialized&&Math.abs(angle-(open(v)?45:0))>0.25F;}
    @Override public void onEvent(StationView v,SceneEvent event){
        if(event instanceof SceneEvent.Click c&&"lid".equals(c.node())&&c.button()==0){
            // Diegesis can emit Click without a Stroke for a stationary press.
            if(!dragging)toggle(v);
            return;
        }
        if(event instanceof SceneEvent.Stroke s&&"lid".equals(s.node())&&s.button()==0){
            switch(s.phase()){
                case START -> {dragging=true;startedOpen=open(v);startX=s.point().x();startZ=s.point().z();travel=0;preview=0;}
                case MOVE -> {
                    if(!dragging)return;
                    travel=Math.max(travel,(float)Math.hypot(s.point().x()-startX,s.point().z()-startZ));
                    preview=Mth.clamp(travel/3F,0,1);
                }
                case END -> {
                    if(!dragging)return;
                    dragging=false;
                    // A click remains accessible; a deliberate drag previews the real turn.
                    if(startedOpen==open(v))toggle(v);
                }
                default -> {}
            }
        }
    }
    private void toggle(StationView v){
        // Click and Stroke END can describe the same physical release.
        if(clock-lastAction<.35F)return;
        lastAction=clock;
        v.sendAction("lid",new CompoundTag());
    }
    @Override public void frame(StationView v,float dt){
        clock+=Math.max(0,dt);
        boolean hidden=v.isBlockHidden();
        v.node("body").ifPresent(n->n.setVisible(hidden));
        var knob=v.node("knob").orElse(null);
        if(knob==null)return;
        knob.setVisible(hidden);
        knob.setOutlineSeenOnly(true);
        knob.setOutlined(hidden&&v.isFocused()&&(dragging||v.node("lid").map(NodeView::isHovered).orElse(false)));
        boolean state=open(v);
        if(!initialized){angle=state?45:0;initialized=true;}
        float target=dragging?(startedOpen?45*(1-preview):45*preview):(state?45:0);
        angle=Mth.lerp(1-(float)Math.exp(-Math.min(dt,.08F)*18),angle,target);
        if(Math.abs(target-angle)<.03F)angle=target;
        knob.rotateTo(0,angle,0,0);
    }
    @Override public void onClose(StationView v){dragging=false;}
}

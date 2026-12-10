package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.scene.Visual;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.impl.client.focus.FocusInput;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** The generated item lies in XY. Yawing 90 degrees places it in the
 * vertical YZ slot; a child rotates around its local normal, never the world Y axis.
 * Native JukeboxBlockEntity still owns the record, song and redstone. */
public final class JukeboxBehavior implements StationBehavior {
    private Item previous,animated,model;
    private boolean initialized,inserting;
    private int auditBand=-1;
    private float age=10,spin,preview;
    private static final float DURATION=1.35F;
    @Override public void onSceneReady(StationView v){initialized=false;age=10;model=null;preview=0;animated=null;previous=null;auditBand=-1;}
    @Override public boolean holdsBlock(StationView v){return age<DURATION;}
    @Override public void frame(StationView v,float dt){
        var turn=v.node("record_turn").orElse(null);
        var node=v.node("disc_motion").orElse(null);
        v.node("case").ifPresent(n->n.setVisible(v.isBlockHidden()));
        if(turn==null||node==null)return;
        dt=Mth.clamp(dt,0,.08F);
        ItemStack record=v.state().getItem(SlotRef.of("items",0));
        Item next=record.isEmpty()?null:record.getItem();
        if(initialized&&next!=previous){
            inserting=next!=null;animated=inserting?next:previous;age=0;auditBand=-1;
        }
        initialized=true;previous=next;
        age+=dt;
        boolean anim=animated!=null&&age<DURATION;
        var input=FocusInput.get();
        var carried=v.isFocused()?input.carried():null;
        var hover=v.isFocused()?input.hovered():null;
        boolean offered=!anim&&next==null&&carried!=null&&carried.stack().has(DataComponents.JUKEBOX_PLAYABLE)
            &&hover!=null&&"record".equals(hover.id());
        preview=Mth.lerp(1-(float)Math.exp(-dt*22),preview,offered?1:0);
        Item showing=anim?animated:offered?carried.stack().getItem():next;
        boolean visible=showing!=null&&v.isBlockHidden()&&(anim||offered||next!=null);
        node.setVisible(visible);
        node.setOutlineSeenOnly(true);
        node.setOutlined(visible&&v.isFocused()&&!anim&&next!=null&&v.node("record").map(NodeView::isHovered).orElse(false));
        if(v.isFocused())v.setCarriedHidden(offered||anim&&!inserting);
        if(!visible)return;
        if(model!=showing){
            model=showing;node.setVisual(Visual.ofItem(showing).withAnchor(new Vector3f(8,8,8)).withItemDisplay(ItemDisplayContext.FIXED));
        }
        // Rotation to the correct upright plane happens before downward motion.
        // The disc's centre enters from above and stops inside the hollow case.
        float t=anim?Mth.clamp(age/DURATION,0,1):next!=null?1:0;
        if(anim&&!inserting)t=1-t;
        float lift=Mth.clamp((t-.20F)/.80F,0,1);
        lift=lift*lift*(3-2*lift);
        float angle=90;
        float offset=6.4F-14.0F*lift;
        turn.moveTo(0,offset,0,0);
        turn.rotateTo(0,angle,0,0);
        // Log distinct rendered progress bands only during actual CI animation.
        if(anim&&v.isFocused()&&"1".equals(System.getenv("MCSTUDIO_UI_TEST"))){
            int band=Math.min(9,(int)(age/DURATION*10));
            if(band!=auditBand){
                auditBand=band;
                org.slf4j.LoggerFactory.getLogger("MCStudio/HandsOnAudit").info(
                    "MCSTUDIO_RECORD_MOTION {} {} {} {}",inserting?"insert":"eject",band,16+offset,angle);
            }
        }
        spin=(spin+dt*(next!=null?120:0))%360;
        node.rotateTo(0,0,anim||offered?0:spin,0);
    }
    @Override public void onClose(StationView v){v.setCarriedHidden(false);}
}

package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.scene.Visual;
import com.pockyl.diegesis.api.state.SlotRef;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** A physical slotted case, with an item model on an independently animated axis.
 * The vanilla block entity remains the sole authoritative record and playback owner. */
public final class JukeboxBehavior implements StationBehavior {
    private Item previous,animated;
    private boolean initialized,inserting;
    private float age=10;
    @Override public void onSceneReady(StationView v){initialized=false;age=10;}
    @Override public boolean holdsBlock(StationView v){return age<0.85F;}
    @Override public void frame(StationView v,float dt){
        var node=v.node("disc_motion").orElse(null);
        v.node("case").ifPresent(n->n.setVisible(v.isBlockHidden()));
        if(node==null)return;
        ItemStack record=v.state().getItem(SlotRef.of("items",0));
        Item next=record.isEmpty()?null:record.getItem();
        if(initialized&&next!=previous){
            inserting=next!=null;animated=inserting?next:previous;age=0;
            if(animated!=null)node.setVisual(Visual.ofItem(animated).withAnchor(new Vector3f(8,8,8)).withItemDisplay(ItemDisplayContext.FIXED));
        }
        initialized=true;previous=next;
        age+=Mth.clamp(dt,0,.08F);
        boolean anim=animated!=null&&age<.85F&&v.isBlockHidden();
        node.setVisible(anim);
        if(v.isFocused())v.setCarriedHidden(anim&&!inserting);
        if(!anim)return;
        // Authored origin (8,16,8), narrow slot along Z, vertical disc in YZ.
        float t=Mth.clamp(age/.85F,0,1);
        if(!inserting)t=1-t;
        float turn=Mth.clamp(t/.33F,0,1);
        float drop=Mth.clamp((t-.33F)/.67F,0,1);
        turn=turn*turn*(3-2*turn);drop=drop*drop*(3-2*drop);
        node.moveTo(0,6.3F-13F*drop,0,0);
        node.rotateTo(90*(1-turn),90,0,0);
    }
    @Override public void onClose(StationView v){v.setCarriedHidden(false);}
}

package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.scene.Visual;
import com.pockyl.diegesis.api.state.SlotRef;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Native knife model with separate visual transform, driven by pointer and confirmed server cuts.
 * Slot coordinates stay fixed. Other players observe the same confirmed strike sequence.
 */
public final class CookeryBoardBehavior implements StationBehavior {
    private static final SlotRef KNIFE=SlotRef.of("knife");
    private Item model;
    private float x=13,z=8,grip;
    private float strike=10;
    private float serial;
    private boolean initialized;
    @Override public void onSceneReady(StationView view){model=null;initialized=false;strike=10;}
    @Override public void frame(StationView view,float dt){
        dt=Mth.clamp(dt,0,0.08F);
        NodeView tool=view.node("knife_motion").orElse(null);
        NodeView turn=view.node("knife_turn").orElse(null);
        if(tool==null||turn==null)return;
        ItemStack knife=view.state().getItem(KNIFE);
        float next=view.state().getControl("cut_serial");
        if(initialized&&next!=serial){strike=0;x=8;z=8;grip=1;}
        initialized=true;serial=next;
        if(knife.isEmpty()){tool.setVisible(false);model=null;return;}
        if(model!=knife.getItem()){model=knife.getItem();tool.setVisual(Visual.ofItem(model).withAnchor(new org.joml.Vector3f(8,8,8)));}
        tool.setVisible(true);
        float tx=13,tz=8,targetGrip=0;
        if(view.isFocused()){
            var cursor=view.cursorOn(2.5F);
            if(cursor.isPresent()){
                var p=cursor.get();
                if(p.x>=5.4F&&p.x<=11.4F&&p.z>=4.2F&&p.z<=11.6F){
                    tx=Mth.clamp(p.x,6,10);tz=Mth.clamp(p.z,5,11);targetGrip=1;
                }
            }
        }
        if(strike<0.26F){tx=8;tz=8;targetGrip=1;}
        float follow=1-(float)Math.exp(-18*dt);
        x=Mth.lerp(follow,x,tx);z=Mth.lerp(follow,z,tz);grip=Mth.lerp(follow,grip,targetGrip);
        float y=2.75F+4.3F*grip;
        float pitch=90F*(1-grip);
        if(strike<0.30F){
            // Quick downstroke, short contact, slower recovery. No repeated strike until server accepts another cut.
            float dip=strike<0.065F?strike/0.065F:Math.max(0,1-(strike-0.065F)/0.235F);
            y-=3.0F*dip;
        }
        // Parent yaw aligns the blade with the native food cuts (along Z).
        // Child keeps the blade edge down instead of adding roll after yaw.
        turn.moveTo(x-14,y-2.5F,z-8,0);
        // Reverse horizontal direction only: handle toward the operator (north / -Z),
        // blade toward the far side. Y is unchanged, so the cutting edge stays down.
        turn.rotateTo(0,-90,0,0);
        tool.rotateTo(pitch,0,0,0);
        strike+=dt;
    }
}

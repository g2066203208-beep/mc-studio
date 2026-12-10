package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Visual;
import com.pockyl.diegesis.api.state.SlotRef;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Follow the player's gesture with the actual utensil model; the original
 * Cookery renderer animates the real ingredients from its native stir seed. */
public final class CookeryWokBehavior implements StationBehavior {
    private static final float BLADE_RADIUS=3.1F;
    private boolean held,ready,tossHeld;
    private float tossX,tossZ,tossDistance,tossSerial,tossAge=10;
    private boolean tossInitialized;
    private float grip;
    private float x=18,z=8,age=10,serial,clock,lastSent=-10,prevX,prevZ,travel;
    private Item model;
    @Override public boolean onItemClick(StationView v,String node,ItemStack stack,int button,boolean shift){
        if(!"mouth".equals(node)&&!"stir_area".equals(node))return false;
        v.sendAction("use",new CompoundTag());return true;
    }
    @Override public boolean onInventoryShiftClick(StationView v,int slot,ItemStack stack){
        return false; // Native inventory shift-click remains available for the shovel slot.
    }
    @Override public void onEvent(StationView v,SceneEvent e){
        if(e instanceof SceneEvent.Click click && ("mouth".equals(click.node())||"stir_area".equals(click.node()))&&click.button()==1){
            v.sendAction("back",new CompoundTag());return;
        }
        if(!(e instanceof SceneEvent.Stroke s))return;
        if("pan_handle".equals(s.node())&&s.button()==0){
            switch(s.phase()){
                case START -> {
                    tossHeld=!v.state().getItem(SlotRef.of("shovel")).isEmpty()&&tossAge>.85F;
                    tossX=s.point().x();tossZ=s.point().z();tossDistance=0;
                }
                case MOVE -> {
                    if(tossHeld)tossDistance=Math.max(tossDistance,(float)Math.hypot(s.point().x()-tossX,s.point().z()-tossZ));
                }
                case END -> {
                    if(tossHeld&&tossDistance>=1.25F){
                        CompoundTag data=new CompoundTag();data.putFloat("x",0);data.putFloat("z",-1);
                        v.sendAction("toss",data);
                    }
                    tossHeld=false;tossDistance=0;
                }
                default -> {}
            }
            return;
        }
        if(!"stir_area".equals(s.node())||tossHeld||tossAge<.85F)return;
        switch(s.phase()){
            case START -> {
                held=!v.state().getItem(SlotRef.of("shovel")).isEmpty();
                travel=0;
                float dx=s.point().x()-8,dz=s.point().z()-8;
                float scale=Math.min(1,BLADE_RADIUS/Math.max(.001F,(float)Math.hypot(dx,dz)));
                prevX=8+dx*scale;prevZ=8+dz*scale;
            }
            case MOVE -> {
                if(!held)return;
                // Measure the same bounded work-plane path as the visible utensil.
                float px=s.point().x(),pz=s.point().z();
                float dx=px-8,dz=pz-8;
                float scale=Math.min(1,BLADE_RADIUS/Math.max(.001F,(float)Math.hypot(dx,dz)));
                px=8+dx*scale;pz=8+dz*scale;
                float distance=(float)Math.hypot(px-prevX,pz-prevZ);
                if(distance<.12F)return;
                travel+=distance;prevX=px;prevZ=pz;
                if(travel>=3.5F&&clock-lastSent>=.26F){send(v,px,pz);travel=0;}
            }
            case END -> {
                // A click, stationary hold or release is not a stirring stroke.
                // Do not send a second action after a previously accepted move.
                held=false;travel=0;
            }
            default -> {}
        }
    }
    private void send(StationView v,float px,float pz){
        if(v.state().getItem(SlotRef.of("shovel")).isEmpty())return;
        CompoundTag data=new CompoundTag();
        data.putFloat("x",Mth.clamp((px-8)/5,-1,1));data.putFloat("z",Mth.clamp((pz-8)/5,-1,1));
        lastSent=clock;v.sendAction("stir",data);
    }
    @Override public void onSceneReady(StationView v){held=false;ready=false;model=null;travel=0;grip=0;x=18;z=8;age=10;clock=0;lastSent=-10;tossHeld=false;tossAge=10;tossInitialized=false;}
    @Override public void onClose(StationView v){held=false;travel=0;tossHeld=false;}
    @Override public boolean holdsBlock(StationView v){return tossAge<.85F;}
    @Override public void frame(StationView v,float dt){
        dt=Mth.clamp(dt,0,.08F);clock+=dt;
        float nextToss=v.state().getControl("toss_serial");
        if(tossInitialized&&nextToss!=tossSerial){tossAge=0;held=false;travel=0;}
        tossInitialized=true;tossSerial=nextToss;tossAge+=dt;
        var block=v.level().getBlockState(v.pos());
        boolean supported=false;
        for(var property:block.getProperties())if(property instanceof net.minecraft.world.level.block.state.properties.BooleanProperty b&&b.getName().equals("has_base"))supported=block.getValue(b);
        final boolean showSupport=supported&&v.isBlockHidden();
        v.node("pan_support").ifPresent(n->n.setVisible(showSupport));
        boolean canToss=v.isBlockHidden()&&tossAge>=.85F&&!v.state().getItem(SlotRef.of("shovel")).isEmpty();
        boolean hasOil=false;
        for(var property:block.getProperties())if(property instanceof net.minecraft.world.level.block.state.properties.BooleanProperty b&&b.getName().equals("has_oil"))hasOil=block.getValue(b);
        final boolean usable=canToss&&hasOil;
        v.node("pan_handle").ifPresent(n->{
            n.setTint(0x00FFFFFF);
            n.setEnabled(usable);
            n.setOutlineSeenOnly(false);
            n.setOutlined(v.isFocused()&&usable&&(tossHeld||n.isHovered())&&com.pockyl.diegesis.impl.client.focus.FocusInput.get().carried()==null);
        });
        var n=v.node("shovel_motion").orElse(null);
        var pivot=v.node("shovel_pivot").orElse(null);
        var pitch=v.node("shovel_pitch").orElse(null);
        if(n==null||pivot==null||pitch==null)return;
        ItemStack tool=v.state().getItem(SlotRef.of("shovel"));
        if(tool.isEmpty()){n.setVisible(false);model=null;held=false;travel=0;ready=false;return;}
        if(model!=tool.getItem()){model=tool.getItem();n.setVisual(Visual.ofItem(model)
            .withAnchor(new org.joml.Vector3f(12,12,8))
            .withItemDisplay(net.minecraft.world.item.ItemDisplayContext.NONE));}
        n.setVisible(true);
        n.setOutlineSeenOnly(true);
        n.setOutlined(v.isFocused()&&(held||v.node("shovel").map(NodeView::isHovered).orElse(false)));
        float next=v.state().getControl("stir_serial");
        if(ready&&next!=serial&&tossAge>=.85F)age=0;
        serial=next;ready=true;
        float tx=18,tz=8;
        if(held&&v.isFocused()){
            var cursor=v.cursorOn(5);
            if(cursor.isPresent()){
                float dx=cursor.get().x-8,dz=cursor.get().z-8;
                float scale=Math.min(1,BLADE_RADIUS/Math.max(.001F,(float)Math.hypot(dx,dz)));
                tx=8+dx*scale;tz=8+dz*scale;
            }
        }else if(age<.38F){
            tx=8+Mth.clamp(v.state().getControl("stir_x")*5,-BLADE_RADIUS,BLADE_RADIUS);
            tz=8+Mth.clamp(v.state().getControl("stir_z")*5,-BLADE_RADIUS,BLADE_RADIUS);
        }
        float follow=1-(float)Math.exp(-18*dt);
        x=Mth.lerp(follow,x,tx);z=Mth.lerp(follow,z,tz);
        float dip=age<.38F?(float)Math.sin(age/.38F*Math.PI):0;
        // Original pot: base top Y=1, rim top Y=4, inner X/Z=3..13.
        // Anchor the blade instead of the item's centre; local XY sprite has its
        // blade upper-right, handle lower-left. Rotate in nested nodes so the
        // handle rises toward the operator (-Z) and never becomes the working tip.
        boolean working=(held||age<.38F)&&tossAge>=.85F;
        grip=Mth.lerp(follow,grip,working?1:0);
        float height=Mth.lerp(grip,.8F,3.0F)-.55F*dip*grip;
        // Lift across the near rim when travelling between rest and work.
        float cross=Mth.clamp(1-Math.abs(x-13.2F)/2.3F,0,1);
        height=Math.max(height,cross*5.6F);
        pivot.moveTo(x-18,height-.8F,z-8,0);
        pivot.rotateTo(0,0,0,0);
        pitch.rotateTo(Mth.lerp(grip,-90,-42-8*dip),0,0,0);
        n.rotateTo(0,0,-135,0);
        age+=dt;
    }
}

package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Visual;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import java.util.List;

/** Reuses the exact Hands-On Delight ladle asset and Diegesis liquid renderer.
 * Native stockpot owns ingredients, soup base, heat, recipe and output. */
final class StockpotStir {
    private static final ResourceLocation BROTH=ResourceLocation.fromNamespaceAndPath("handson_delight","broth");
    private boolean held,known;
    private float x,z,serial,send,clock,swirl,angle,grip,rippleClock;
    private int previousCount=-1;
    void reset(){held=false;known=false;x=z=swirl=angle=grip=0;previousCount=-1;}
    void event(StationView v,SceneEvent e){
        if(!(e instanceof SceneEvent.Stroke s)||!"ladle".equals(s.node()))return;
        switch(s.phase()){
            case START->held=true;
            case END->held=false;
            default->{}
        }
    }
    void frame(StationView v,float dt,boolean available){
        dt=Mth.clamp(dt,0,.08F);clock+=dt;
        var be=v.level().getBlockEntity(v.pos());
        boolean water=false,hot=false;int status=0,servings=0,max=1;
        List<?> inputs=List.of();
        try{if(be!=null){
            water=be.getClass().getMethod("getSoupBaseId").invoke(be).toString().equals("minecraft:water");
            hot=Boolean.TRUE.equals(be.getClass().getMethod("hasHeatSource",net.minecraft.world.level.Level.class).invoke(be,v.level()));
            status=((Number)be.getClass().getMethod("getStatus").invoke(be)).intValue();
            servings=((Number)be.getClass().getMethod("getTakeoutCount").invoke(be)).intValue();
            if(be.getClass().getMethod("getResult").invoke(be) instanceof ItemStack r)max=Math.max(1,Math.min(9,r.getCount()));
            if(be.getClass().getMethod("getInputs").invoke(be) instanceof List<?> l)inputs=l;
        }}catch(ReflectiveOperationException ignored){}
        boolean show=available&&water&&status>0&&net.neoforged.fml.ModList.get().isLoaded("handson_delight");
        if(!show)held=false;
        float next=v.state().getControl("stir_serial");
        float tx=0,tz=0;
        if(held&&v.isFocused()){
            var cursor=v.cursorOn(7).orElse(new Vector3f(8,7,8));
            tx=cursor.x-8;tz=cursor.z-8;
            float scale=Math.min(1,2.3F/Math.max(.001F,(float)Math.hypot(tx,tz)));tx*=scale;tz*=scale;
            if(clock-send>.21F&&Math.hypot(tx-x,tz-z)>.12){
                CompoundTag tag=new CompoundTag();tag.putFloat("x",tx/2.3F);tag.putFloat("z",tz/2.3F);
                v.sendAction("stir",tag);send=clock;
            }
        }else if(known&&next!=serial){tx=v.state().getControl("stir_x")*2.3F;tz=v.state().getControl("stir_z")*2.3F;send=clock;}
        else if(!v.isFocused()&&clock-send<.4F){tx=v.state().getControl("stir_x")*2.3F;tz=v.state().getControl("stir_z")*2.3F;}
        serial=next;known=true;
        float follow=1-(float)Math.exp(-15*dt);
        float oldX=x,oldZ=z;
        x=Mth.lerp(follow,x,tx);z=Mth.lerp(follow,z,tz);
        float motion=(float)Math.hypot(x-oldX,z-oldZ);
        float torque=oldX*z-oldZ*x;
        swirl=Mth.lerp(1-(float)Math.exp(-3*dt),swirl,held?Mth.clamp(torque*18,-2,2):0);
        angle+=swirl*dt;
        grip=Mth.lerp(follow,grip,held||motion>.05F?1:0);
        final float reachX=x,reachZ=z;
        v.node("ladle").ifPresent(n->{
            n.setVisible(show);n.setEnabled(show);
            n.moveTo(reachX,0,reachZ,0);
            n.rotateTo(-reachZ*3,0,22.5F*grip+reachX*3,0);
            n.setOutlined(show&&v.isFocused()&&(held||n.isHovered()));
        });
        int biome=BiomeColors.getAverageWaterColor(v.level(),v.pos());
        final int color=(status==3?0xF0A67D45:0xA0000000|biome);
        final float fraction=status==3?Math.max(.06F,Math.min(1,(float)servings/max)):1;
        final boolean heated=hot;
        int count=0;for(Object o:inputs)if(o instanceof ItemStack a&&!a.isEmpty())count++;
        final boolean added=previousCount>=0&&count>previousCount;previousCount=count;
        rippleClock-=dt;
        final boolean ripple=motion>.015F&&rippleClock<=0;
        if(ripple){rippleClock=.09F;
            if(v.isFocused()&&"1".equals(System.getenv("MCSTUDIO_UI_TEST")))org.slf4j.LoggerFactory.getLogger("MCStudio/HandsOnAudit").info("MCSTUDIO_STOCKPOT_STIR {} {} {}",x,z,swirl);
        }
        v.node("broth").ifPresent(n->{
            n.setVisible(show);
            if(!show)return;
            n.showLiquid(BROTH,fraction);n.setLiquidColor(color);
            n.setCurrent(swirl);n.setWakeLook(statusColor(color),.25F);
            n.setFoam(heated?.13F:0,0xA0FFFFFF);
            n.setFloatingObstacles(8+x,8+z,1.05F);
            if(ripple){n.ripple(8+x,8+z,.17F);n.leaveWake(8+x,8+z,1.2F,.25F);}
            if(added)n.ripple(8,8,.5F);
        });
        if(show&&hot&&Math.floor(clock*6)!=Math.floor((clock-dt)*6))
            v.spawnInLiquid(DiegesisParticles.BUBBLE,"broth",1,0xE0FFFFFF,new Vector3f(0,3.5F,0));
        for(int i=0;i<9;i++){
            ItemStack item=i<inputs.size()&&inputs.get(i) instanceof ItemStack a?a:ItemStack.EMPTY;
            final float theta=angle+i*2.39996F;final float radius=1.3F+(i%3)*.52F;
            v.node("soup_item_"+i).ifPresent(n->{
                n.setVisible(show&&!item.isEmpty());
                if(!show||item.isEmpty())return;
                n.setVisual(Visual.ofItem(item.getItem()));
                n.moveTo((float)Math.cos(theta)*radius,.12F*(float)Math.sin(theta*2+clock),(float)Math.sin(theta)*radius,0);
                n.rotateTo(90,0,theta*57.2958F,0);
            });
        }
    }
    private static float statusColor(int argb){return (argb>>>24)>200?9:1.2F;}
}

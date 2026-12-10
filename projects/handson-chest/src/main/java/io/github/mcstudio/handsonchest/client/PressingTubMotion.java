package io.github.mcstudio.handsonchest.client;
import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.scene.Visual;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import org.joml.Vector3f;

/** Real fallOn still owns every press; visual changes read the native tank and fruit slot. */
public final class PressingTubMotion {
    private int lastAmount=-1,lastCount=-1;
    private float level,pulse,drain,clock;
    private ItemStack lastFruit=ItemStack.EMPTY,pressedFruit=ItemStack.EMPTY;
    public static boolean supported(BlockEntity be){
        if(be==null||be.isRemoved()||!net.neoforged.fml.ModList.get().isLoaded("handson_delight"))return false;
        for(var p:be.getBlockState().getProperties())if(p instanceof BooleanProperty b&&b.getName().equals("tilt")&&be.getBlockState().getValue(b))return false;
        return true;
    }
    public void reset(){lastAmount=-1;lastCount=-1;pulse=0;lastFruit=ItemStack.EMPTY;pressedFruit=ItemStack.EMPTY;}
    public void frame(StationView v,float dt){
        dt=Mth.clamp(dt,0,.08F);clock+=dt;
        var be=v.level().getBlockEntity(v.pos());
        if(!supported(be)){
            v.node("juice").ifPresent(n->n.setVisible(false));
            for(int i=0;i<16;i++)v.node("fruit_"+i).ifPresent(n->n.setVisible(false));
            return;
        }
        try{
            var items=(IItemHandler)be.getClass().getMethod("getItems").invoke(be);
            var tank=(FluidTank)be.getClass().getMethod("getFluid").invoke(be);
            ItemStack stack=items.getStackInSlot(0);
            int amount=tank.getFluidAmount(),count=stack.getCount();
            if(lastAmount<0)level=amount/1000F;
            boolean pressed=lastAmount>=0&&amount>lastAmount&&count<lastCount;
            if(pressed){
                pulse=1;pressedFruit=lastFruit.copy();
                final int color=IClientFluidTypeExtensions.of(tank.getFluid().getFluid()).getTintColor();
                v.node("juice").ifPresent(n->n.ripple(8,8,.7F));
                v.spawnOnLiquid(DiegesisParticles.SPLASH,"juice",7,color,new Vector3f(0,5,0));
                if("1".equals(System.getenv("MCSTUDIO_UI_TEST")))org.slf4j.LoggerFactory.getLogger("MCStudio/HandsOnAudit").info("MCSTUDIO_TUB_PRESS {} {} {}",v.pos(),count,amount);
            }
            if(amount<lastAmount)drain=1;
            lastAmount=amount;lastCount=count;lastFruit=stack.copy();
            level=Mth.lerp(1-(float)Math.exp(-7*dt),level,amount/1000F);
            pulse=Math.max(0,pulse-dt*3.8F);drain=Math.max(0,drain-dt*2.4F);
            final float fraction=level;
            final int color=amount>0?IClientFluidTypeExtensions.of(tank.getFluid().getFluid()).getTintColor():0xFF9B4571;
            v.node("juice").ifPresent(n->{
                n.setVisible(fraction>.002F);
                if(fraction<=.002F)return;
                n.showLiquid(ResourceLocation.fromNamespaceAndPath("handson_delight","broth"),fraction);
                n.setLiquidColor(color);
                n.setCurrent(drain*.6F);n.setFoam(pulse*.24F,0xB0FFFFFF);
            });
            int visible=Math.min(16,count);
            for(int i=0;i<16;i++){
                final int index=i;boolean crush=pressedFruit!=ItemStack.EMPTY&&pulse>0&&i==visible&&visible<16;
                ItemStack shown=crush?pressedFruit:stack;
                v.node("fruit_"+i).ifPresent(n->{
                    n.setVisible((index<visible||crush)&&!shown.isEmpty());
                    if(shown.isEmpty())return;
                    n.setVisual(Visual.ofItem(shown.getItem()));
                    float squash=pulse*(1F-index/32F);
                    n.scaleTo(crush?Math.max(.05F,pulse):1F-.16F*squash,0);
                    n.moveTo((index%2==0?-.4F:.4F)*pulse,-.7F*squash,(index%3-1)*.25F*pulse,0);
                    n.rotateTo(0,0,(index*137.5F+8*squash)%360,0);
                });
            }
        }catch(ReflectiveOperationException ignored){}
    }
}

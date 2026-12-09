package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.slf4j.LoggerFactory;
import java.util.List;

/** Tavern's own machines remain authoritative. The pressing tub's jumping /
 * fall-distance mechanic is deliberately left to the actual world block.
 * The barrel focus is the top centre, with its native BE two blocks below. */
public final class TavernAppliances {
    private static final String NS="kaleidoscope_tavern";
    private static final StationSchema SCHEMA=StationSchema.builder().build();
    private static final IntegerProperty INDEX=IntegerProperty.create("index",0,8);
    private static final EnumProperty<AttachFace> LAYER=EnumProperty.create("layer",AttachFace.class);
    private TavernAppliances(){}
    static void register(){
        for(String name:List.of("pressing_tub","barrel")){
            Diegesis.station(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"tavern_"+name))
                .blocks(()->BuiltInRegistries.BLOCK.stream().filter(b->BuiltInRegistries.BLOCK.getKey(b).toString().equals(NS+":"+name)).toList())
                .when(s->!name.equals("barrel")||top(s))
                .orientation(StationType.Orientation.BLOCK).schema(SCHEMA)
                .openWhen((p,pos,state)->!p.isShiftKeyDown()&&resolve(p.level(),pos,state,name)!=null)
                .logic(ctx->new Logic(name)).leaveWhenHurt().register();
        }
    }
    private static boolean top(BlockState s){
        return s.hasProperty(INDEX)&&s.hasProperty(LAYER)&&s.getValue(INDEX)==4&&s.getValue(LAYER)==AttachFace.CEILING;
    }
    private static BlockEntity resolve(Level l,BlockPos pos,BlockState state,String name){
        if(!BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(NS+":"+name))return null;
        BlockPos target=pos;
        if(name.equals("barrel")){
            if(!top(state))return null;
            target=pos.below(2);
            BlockState middle=l.getBlockState(pos.below());
            BlockState bottom=l.getBlockState(target);
            if(!middle.is(state.getBlock())||!bottom.is(state.getBlock())||!middle.hasProperty(INDEX)||!middle.hasProperty(LAYER)||!bottom.hasProperty(INDEX)||!bottom.hasProperty(LAYER))return null;
            if(middle.getValue(INDEX)!=4||middle.getValue(LAYER)!=AttachFace.WALL||bottom.getValue(INDEX)!=4||bottom.getValue(LAYER)!=AttachFace.FLOOR)return null;
        }
        BlockEntity be=l.getBlockEntity(target);
        if(be==null||be.isRemoved())return null;
        String expected=name.equals("barrel")?"BarrelBlockEntity":"PressingTubBlockEntity";
        return be.getClass().getSimpleName().equals(expected)?be:null;
    }
    private static boolean call(BlockEntity be,String method,Player p,ItemStack stack)throws ReflectiveOperationException{
        return Boolean.TRUE.equals(be.getClass().getMethod(method,LivingEntity.class,ItemStack.class).invoke(be,p,stack));
    }
    private static boolean call(BlockEntity be,String method,Player p)throws ReflectiveOperationException{
        return Boolean.TRUE.equals(be.getClass().getMethod(method,LivingEntity.class).invoke(be,p));
    }
    private static final class Logic implements StationLogic{
        private final String name;
        private long last=-1000;
        Logic(String name){this.name=name;}
        @Override public void onCustomAction(StationContext ctx,Player p,String action,CompoundTag data){
            if(ctx.isClientSide()||!ctx.users().contains(p)||ctx.level().getGameTime()-last<4)return;
            BlockEntity be=resolve(ctx.level(),ctx.pos(),ctx.blockState(),name);
            if(be==null)return;
            last=ctx.level().getGameTime();
            boolean barrel=name.equals("barrel");
            try{
                if(action.equals("lid")&&barrel){
                    boolean open=Boolean.TRUE.equals(be.getClass().getMethod("isOpen").invoke(be));
                    call(be,open?"closeLid":"openLid",p);return;
                }
                if(action.equals("take")||action.equals("back")){
                    if(barrel)call(be,"removeIngredient",p);
                    else be.getClass().getMethod("removeIngredient",LivingEntity.class,int.class).invoke(be,p,action.equals("back")?1:64);
                    return;
                }
                if(!action.equals("use"))return;
                ItemStack held=p.inventoryMenu.getCarried();
                if(held.isEmpty())return;
                boolean changed;
                if(barrel){
                    var cap=FluidUtil.getFluidHandler(held);
                    if(cap.isPresent()){
                        boolean full=false;
                        var tank=cap.get();
                        for(int i=0;i<tank.getTanks();i++)full|=!tank.getFluidInTank(i).isEmpty();
                        changed=call(be,full?"addFluid":"removeFluid",p,held);
                    }else changed=call(be,"addIngredient",p,held);
                }else{
                    changed=call(be,"getResult",p,held)||Boolean.TRUE.equals(be.getClass().getMethod("addIngredient",ItemStack.class).invoke(be,held));
                }
                if(changed){
                    p.inventoryMenu.setCarried(held.isEmpty()?ItemStack.EMPTY:held);
                    p.getInventory().setChanged();be.setChanged();
                }
            }catch(ReflectiveOperationException e){LoggerFactory.getLogger("MCStudio/Tavern").error("Native "+name+" action failed",e);}
        }
    }
}

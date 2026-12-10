package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.state.ControlSpec;
import com.pockyl.diegesis.api.station.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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
    private static final StationSchema TUB=StationSchema.builder().tank("juice",com.pockyl.diegesis.api.state.TankSpec.of(1000)).build();
    private static final StationSchema SHAKER=StationSchema.builder().control("lid_open",ControlSpec.stepped(0,1,1,0).locked()).build();
    private static final TagKey<Item> COCKTAIL=TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath(NS,"cocktail_ingredient"));
    private TavernAppliances(){}
    static void register(){
        for(String name:List.of("pressing_tub","barrel","tap","shaker")){
            var builder=Diegesis.station(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"tavern_"+name))
                .blocks(()->BuiltInRegistries.BLOCK.stream().filter(b->BuiltInRegistries.BLOCK.getKey(b).toString().equals(NS+":"+name)).toList())
                .when(s->!name.equals("barrel")||top(s))
                .orientation(StationType.Orientation.BLOCK).schema(name.equals("shaker")?SHAKER:name.equals("pressing_tub")?TUB:SCHEMA)
                .openWhen((p,pos,state)->!p.isShiftKeyDown()&&resolve(p.level(),pos,state,name)!=null)
                .logic(ctx->new Logic(name)).leaveWhenHurt();
            if(name.equals("tap"))builder.hidesBlock();
            if(name.equals("pressing_tub"))builder.idleLogic();
            builder.register();
        }
    }
    private static boolean top(BlockState s){
        return barrelPart(s,AttachFace.CEILING);
    }
    private static boolean barrelPart(BlockState s,AttachFace face){
        int index=-1;AttachFace layer=null;
        for(var property:s.getProperties()){
            if(property instanceof IntegerProperty i&&i.getName().equals("index"))index=s.getValue(i);
            if(property instanceof EnumProperty<?> e&&e.getName().equals("layer")&&s.getValue(e) instanceof AttachFace a)layer=a;
        }
        return index==4&&layer==face;
    }
    private static BlockEntity resolve(Level l,BlockPos pos,BlockState state,String name){
        if(!BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(NS+":"+name))return null;
        BlockPos target=pos;
        if(name.equals("barrel")){
            if(!top(state))return null;
            target=pos.below(2);
            BlockState middle=l.getBlockState(pos.below());
            BlockState bottom=l.getBlockState(target);
            if(!middle.is(state.getBlock())||!bottom.is(state.getBlock())||!barrelPart(middle,AttachFace.WALL)||!barrelPart(bottom,AttachFace.FLOOR))return null;
        }
        BlockEntity be=l.getBlockEntity(target);
        if(be==null||be.isRemoved())return null;
        String expected=switch(name){case "barrel"->"BarrelBlockEntity";case "tap"->"TapBlockEntity";case "shaker"->"ShakerBlockEntity";default->"PressingTubBlockEntity";};
        return be.getClass().getSimpleName().equals(expected)?be:null;
    }
    private static boolean call(BlockEntity be,String method,Player p,ItemStack stack)throws ReflectiveOperationException{
        return Boolean.TRUE.equals(be.getClass().getMethod(method,LivingEntity.class,ItemStack.class).invoke(be,p,stack));
    }
    private static boolean call(BlockEntity be,String method,Player p)throws ReflectiveOperationException{
        return Boolean.TRUE.equals(be.getClass().getMethod(method,LivingEntity.class).invoke(be,p));
    }
    private static void nativeInteract(StationContext ctx,Player p,boolean protectedMethod)throws ReflectiveOperationException{
        Level level=ctx.level();
        BlockState state=level.getBlockState(ctx.pos());
        var block=state.getBlock();
        Class<?>[] signature={ItemStack.class,BlockState.class,Level.class,BlockPos.class,Player.class,InteractionHand.class,BlockHitResult.class};
        var method=protectedMethod?block.getClass().getDeclaredMethod("useItemOn",signature):block.getClass().getMethod("useItemOn",signature);
        if(protectedMethod&&!method.trySetAccessible())return;
        Direction side=state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)?state.getValue(BlockStateProperties.HORIZONTAL_FACING):Direction.UP;
        // The native handler owns the tap's delayed dispensing, source checks
        // and sounds; the shaker's native pickup preserves its components.
        method.invoke(block,p.getMainHandItem(),state,level,ctx.pos(),p,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(ctx.pos()),side,ctx.pos(),false));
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
                if(name.equals("tap")){
                    if(action.equals("lid")){
                        var before=ctx.level().getBlockState(ctx.pos());
                        nativeInteract(ctx,p,false);
                        var after=ctx.level().getBlockState(ctx.pos());
                        if("1".equals(System.getenv("MCSTUDIO_UI_TEST")))
                            LoggerFactory.getLogger("MCStudio/Tavern").info("MCSTUDIO_TAP_NATIVE {} {}",
                                before.getValue(BlockStateProperties.OPEN),after.getValue(BlockStateProperties.OPEN));
                    }
                    return;
                }
                if(name.equals("shaker")){
                    if(action.equals("lid")){
                        if(!p.inventoryMenu.getCarried().isEmpty())return;
                        ctx.state().setControl("lid_open",ctx.state().getControl("lid_open")>.5F?0:1);
                        return;
                    }
                    if(action.equals("take")){
                        if(ctx.state().getControl("lid_open")>.5F)return;
                        // Original pickup uses the real main hand. Never replace
                        // a selected item with a fake empty stack.
                        if(p.getMainHandItem().isEmpty()&&p.inventoryMenu.getCarried().isEmpty())nativeInteract(ctx,p,true);
                    }else if(action.equals("use")){
                        ItemStack stack=p.inventoryMenu.getCarried();
                        if(ctx.state().getControl("lid_open")>.5F&&!stack.isEmpty()&&stack.is(COCKTAIL)&&Boolean.TRUE.equals(be.getClass().getMethod("addIngredient",ItemStack.class,LivingEntity.class).invoke(be,stack,p))){
                            p.inventoryMenu.setCarried(stack.isEmpty()?ItemStack.EMPTY:stack);
                            p.getInventory().setChanged();
                        }
                    }
                    return;
                }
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

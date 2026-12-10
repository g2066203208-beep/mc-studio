package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.state.ControlSpec;
import com.pockyl.diegesis.api.station.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.fluids.FluidUtil;
import java.lang.reflect.Method;
import java.util.List;
import org.slf4j.LoggerFactory;

/** No copied inventory, fabricated heat or recipe timer. All processing uses the
 * original block entity. The millstone still requires a legitimate bound animal. */
public final class CookeryAppliances {
    private static final String NS="kaleidoscope_cookery";
    private static final StationSchema SCHEMA=StationSchema.builder().build();
    private static final StationSchema STOCKPOT=StationSchema.builder()
        .tank("broth",com.pockyl.diegesis.api.state.TankSpec.of(100))
        .control("stir_serial",ControlSpec.stepped(0,100000,100000,0).locked())
        .control("stir_x",ControlSpec.range(-1,1,0).locked())
        .control("stir_z",ControlSpec.range(-1,1,0).locked()).build();
    private static final StationSchema TEAPOT=StationSchema.builder().control("lid_open",ControlSpec.stepped(0,1,1,0).locked()).control("transfer_serial",ControlSpec.stepped(0,100000,100000,0).locked()).control("transfer_kind",ControlSpec.stepped(0,3,3,0).locked()).build();
    private CookeryAppliances(){}
    static void register(){
        for(String name:List.of("steamer","stockpot","teapot","millstone")){
            String method=switch(name){
                case "steamer"->"placeFood";
                case "stockpot"->"addSoupBase";
                case "teapot"->"addTeaFluid";
                default->"onPutItem";
            };
            var builder=Diegesis.station(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_"+name))
                .blocks(()->BuiltInRegistries.BLOCK.stream().filter(b->BuiltInRegistries.BLOCK.getKey(b).toString().equals(NS+":"+name)).toList())
                .orientation(StationType.Orientation.BLOCK).schema(name.equals("teapot")?TEAPOT:name.equals("stockpot")?STOCKPOT:SCHEMA)
                .openWhen((p,pos,state)->!p.isShiftKeyDown()&&supports(p.level().getBlockEntity(pos),method,name))
                .logic(ctx->new Logic(name)).leaveWhenHurt();
            if(name.equals("steamer")||name.equals("stockpot"))builder.hidesBlock();
            builder.register();
        }
    }
    private static boolean supports(BlockEntity be,String method,String name){
        if(be==null)return false;
        try{
            if(name.equals("millstone"))be.getClass().getMethod(method,Level.class,ItemStack.class);
            else be.getClass().getMethod(method,Level.class,LivingEntity.class,ItemStack.class);
            return true;
        }catch(ReflectiveOperationException e){return false;}
    }
    private static boolean call(BlockEntity be,String method,Level l,Player p,ItemStack s)throws ReflectiveOperationException{
        return Boolean.TRUE.equals(be.getClass().getMethod(method,Level.class,LivingEntity.class,ItemStack.class).invoke(be,l,p,s));
    }
    private static boolean call(BlockEntity be,String method,Level l,Player p)throws ReflectiveOperationException{
        return Boolean.TRUE.equals(be.getClass().getMethod(method,Level.class,LivingEntity.class).invoke(be,l,p));
    }
    private static boolean bool(BlockEntity be,String method)throws ReflectiveOperationException{
        return Boolean.TRUE.equals(be.getClass().getMethod(method).invoke(be));
    }
    private static final class Logic implements StationLogic{
        private final String name;
        private long last=-1000,lastTransfer=-1000;
        private int transferSerial,stirSerial;
        Logic(String name){this.name=name;}
        @Override public void onCustomAction(StationContext ctx,Player p,String action,CompoundTag data){
            if(ctx.isClientSide()||!ctx.users().contains(p)||ctx.level().getGameTime()-last<4)return;
            BlockEntity be=ctx.blockEntity();
            if(be==null||be.isRemoved())return;
            last=ctx.level().getGameTime();
            Level l=ctx.level();
            var state=l.getBlockState(be.getBlockPos());
            BooleanProperty lidProperty=NativeProperties.bool(state,"has_lid");
            boolean lid=lidProperty!=null&&state.getValue(lidProperty);
            try{
                if(name.equals("teapot")&&l.getGameTime()-lastTransfer<24)return;
                if(action.equals("stir")&&name.equals("stockpot")&&!lid){
                    float x=data.getFloat("x"),z=data.getFloat("z");
                    if(!Float.isFinite(x)||!Float.isFinite(z)||x*x+z*z>1.05F)return;
                    ctx.state().setControl("stir_x",x);
                    ctx.state().setControl("stir_z",z);
                    ctx.state().setControl("stir_serial",++stirSerial%100001);
                    return; // visual stirring, never falsify native recipe progress
                }
                if(action.equals("lid")){
                    if(name.equals("teapot")){
                        if(p.inventoryMenu.getCarried().isEmpty())ctx.state().setControl("lid_open",ctx.state().getControl("lid_open")>.5F?0:1);
                        return;
                    }
                    if(name.equals("steamer")){
                        if(lidProperty!=null&&(lid||!l.getBlockState(be.getBlockPos().above()).is(state.getBlock())))
                            l.setBlockAndUpdate(be.getBlockPos(),state.setValue(lidProperty,!lid));
                    }else if(name.equals("stockpot")&&lid){
                        // Native lid removal writes to main hand if passed an empty stack.
                        // Never overwrite an unrelated held item; with a nonempty hand
                        // the upstream implementation drops the lid instead.
                        call(be,"onLitClick",l,p,p.getMainHandItem());
                    }
                    return;
                }
                if(action.equals("take")){
                    if(name.equals("steamer")&&!lid){
                        // Avoid the upstream empty-basket dismantle gesture here.
                        Object contents=be.getClass().getMethod("getItems").invoke(be);
                        if(contents instanceof List<?> items&&items.stream().anyMatch(i->i instanceof ItemStack s&&!s.isEmpty()))call(be,"takeFood",l,p);
                    }else if(name.equals("teapot")&&ctx.state().getControl("lid_open")<.5F)call(be,"takeTeapot",l,p);
                    return;
                }
                if(action.equals("back")){
                    if(name.equals("teapot")&&ctx.state().getControl("lid_open")>.5F)call(be,"removeIngredient",l,p);
                    else if(name.equals("stockpot")&&!lid&&p.getMainHandItem().isEmpty())call(be,"removeIngredient",l,p);
                    return;
                }
                if(!action.equals("use"))return;
                int from=data.contains("from")?data.getInt("from"):-1;
                if(from< -1||from>=36)return;
                ItemStack held=from<0?p.inventoryMenu.getCarried():p.getInventory().getItem(from);
                if(held.isEmpty())return;
                int transferKind=0;
                if(name.equals("teapot")){
                    if(l.getGameTime()-lastTransfer<24)return;
                    if(held.is(net.minecraft.world.item.Items.WATER_BUCKET))transferKind=1;
                    else if(held.is(net.minecraft.world.item.Items.BUCKET))transferKind=2;
                }
                boolean changed=switch(name){
                    case "steamer" -> !lid&&call(be,"placeFood",l,p,held);
                    case "stockpot" -> !lid&&(call(be,"onLitClick",l,p,held)||call(be,"addSoupBase",l,p,held)
                        ||call(be,"removeSoupBase",l,p,held)||call(be,"addIngredient",l,p,held)||call(be,"takeOutProduct",l,p,held));
                    case "teapot" -> {
                        var cap=FluidUtil.getFluidHandler(held);
                        if(cap.isPresent()){
                            var tank=cap.get();boolean full=false;
                            for(int i=0;i<tank.getTanks();i++)full|=!tank.getFluidInTank(i).isEmpty();
                            if(full!=(ctx.state().getControl("lid_open")>.5F))yield false;
                            yield call(be,full?"addTeaFluid":"removeTeaFluid",l,p,held);
                        }
                        yield ctx.state().getControl("lid_open")>.5F&&call(be,"addIngredient",l,p,held);
                    }
                    case "millstone" -> Boolean.TRUE.equals(be.getClass().getMethod("onPutItem",Level.class,ItemStack.class).invoke(be,l,held));
                    default -> false;
                };
                if(changed){
                    if(transferKind!=0){
                        ctx.state().setControl("transfer_kind",transferKind);
                        ctx.state().setControl("transfer_serial",++transferSerial%100001);
                        lastTransfer=l.getGameTime();
                    }
                    ItemStack kept=held.isEmpty()?ItemStack.EMPTY:held;
                    if(from<0)p.inventoryMenu.setCarried(kept);
                    else if(p.getInventory().getItem(from)==held||p.getInventory().getItem(from).isEmpty())p.getInventory().setItem(from,kept);
                    p.getInventory().setChanged();be.setChanged();
                }
            }catch(ReflectiveOperationException e){LoggerFactory.getLogger("MCStudio/Cookery").error("Native "+name+" action failed",e);}
        }
    }
}

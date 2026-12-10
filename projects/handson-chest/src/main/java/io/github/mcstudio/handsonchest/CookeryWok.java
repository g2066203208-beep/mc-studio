package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.*;
import com.pockyl.diegesis.api.station.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import java.lang.reflect.Method;
import org.slf4j.LoggerFactory;

/** Server authority: the actual Cookery pot owns all food and progress.
 * No new recipe, inventory or substitute finished dish is created. */
public final class CookeryWok {
    private static final String NS="kaleidoscope_cookery";
    public static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_wok");
    private static final TagKey<Item> SHOVELS=TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath(NS,"kitchen_shovel"));
    private static final StationSchema SCHEMA=StationSchema.builder()
        .slots("shovel",1,SlotRules.DEFAULT.maxStack(1).accepts(CookeryWok::isShovel))
        .control("stir_serial",ControlSpec.stepped(0,100000,100000,0).locked())
        .control("toss_serial",ControlSpec.stepped(0,100000,100000,0).locked())
        .control("stir_x",ControlSpec.range(-1,1,0).locked())
        .control("stir_z",ControlSpec.range(-1,1,0).locked()).build();
    private static boolean isShovel(ItemStack s){
        return s.is(SHOVELS)||BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals(NS+":kitchen_shovel");
    }
    private CookeryWok(){}
    static void register(){
        Diegesis.station(ID).blocks(()->BuiltInRegistries.BLOCK.stream()
            .filter(b->BuiltInRegistries.BLOCK.getKey(b).toString().equals(NS+":pot")).toList())
            .orientation(StationType.Orientation.BLOCK).schema(SCHEMA)
            .openWhen((p,pos,state)->!p.isShiftKeyDown()&&Api.of(p.level().getBlockEntity(pos))!=null)
            .logic(ctx->new Logic()).hidesBlock().leaveWhenHurt().register();
    }
    private record Api(Method heat,Method oil,Method add,Method remove,Method stir,Method serve,Method status,Method refresh){
        static Api of(BlockEntity be){
            if(be==null)return null;
            try{
                var c=be.getClass();
                return new Api(c.getMethod("hasHeatSource",Level.class),
                    c.getMethod("onPlaceOil",Level.class,LivingEntity.class,ItemStack.class),
                    c.getMethod("addIngredient",Level.class,LivingEntity.class,ItemStack.class),
                    c.getMethod("removeIngredient",Level.class,LivingEntity.class),
                    c.getMethod("onShovelHit",Level.class,LivingEntity.class,ItemStack.class),
                    c.getMethod("takeOutProduct",Level.class,LivingEntity.class,ItemStack.class),
                    c.getMethod("getStatus"),c.getMethod("refresh"));
            }catch(ReflectiveOperationException ex){return null;}
        }
    }
    private static final class Logic implements StationLogic {
        private final SlotRef SHOVEL=SlotRef.of("shovel");
        private long lastStir=-1000;
        private int serial,tossSerial;
        private long lastToss=-1000;
        @Override public void onCustomAction(StationContext ctx,Player p,String action,CompoundTag data){
            if(ctx.isClientSide()||!ctx.users().contains(p))return;
            var be=ctx.blockEntity();var api=Api.of(be);
            if(api==null)return;
            try{
                int status=((Number)api.status().invoke(be)).intValue();
                boolean heat=Boolean.TRUE.equals(api.heat().invoke(be,ctx.level()));
                var state=ctx.level().getBlockState(be.getBlockPos());
                boolean oil=NativeProperties.value(state,"has_oil");
                if("stir".equals(action)||"toss".equals(action)){
                    boolean toss="toss".equals(action);
                    if(toss&&ctx.level().getGameTime()-lastToss<18)return;
                    ItemStack tool=ctx.state().getItem(SHOVEL);
                    float x=data.getFloat("x"),z=data.getFloat("z");
                    if(!Float.isFinite(x)||!Float.isFinite(z)||!heat||!oil||status>1||
                        !isShovel(tool)||ctx.level().getGameTime()-lastStir<5)return;
                    lastStir=ctx.level().getGameTime();
                    ItemStack copy=tool.copy();
                    if(ctx.level().random.nextDouble()<0.25)copy.hurtAndBreak(1,p,EquipmentSlot.MAINHAND);
                    api.stir().invoke(be,ctx.level(),p,copy);
                    ctx.state().setItem(SHOVEL,copy);
                    ctx.state().setControl("stir_x",Math.max(-1,Math.min(1,x)));
                    ctx.state().setControl("stir_z",Math.max(-1,Math.min(1,z)));
                    ctx.state().setControl("stir_serial",++serial%100001);
                    if(toss){lastToss=ctx.level().getGameTime();ctx.state().setControl("toss_serial",++tossSerial%100001);
                        if("1".equals(System.getenv("MCSTUDIO_UI_TEST")))LoggerFactory.getLogger("MCStudio/Cookery").info("MCSTUDIO_WOK_TOSS {}",tossSerial);}
                    api.refresh().invoke(be);
                    return;
                }
                if("back".equals(action)){
                    if(status==0&&Boolean.TRUE.equals(api.remove().invoke(be,ctx.level(),p)))api.refresh().invoke(be);
                    return;
                }
                if(!"use".equals(action))return;
                int from=data.contains("from")?data.getInt("from"):-1;
                if(from< -1||from>=36)return;
                ItemStack held=from>=0?p.getInventory().getItem(from):p.inventoryMenu.getCarried();
                if(held.isEmpty())return;
                boolean changed=false;
                // Serving stays subject to original carrier and shift restrictions.
                if(status==2||status==3)changed=Boolean.TRUE.equals(api.serve().invoke(be,ctx.level(),p,held));
                else if(heat&&status==0){
                    if(!oil)changed=Boolean.TRUE.equals(api.oil().invoke(be,ctx.level(),p,held));
                    else if(!isShovel(held))changed=Boolean.TRUE.equals(api.add().invoke(be,ctx.level(),p,held));
                }
                if(changed){
                    if(from<0)p.inventoryMenu.setCarried(held.isEmpty()?ItemStack.EMPTY:held);
                    else if(p.getInventory().getItem(from)==held||p.getInventory().getItem(from).isEmpty())
                        p.getInventory().setItem(from,held.isEmpty()?ItemStack.EMPTY:held);
                    p.getInventory().setChanged();api.refresh().invoke(be);
                }
            }catch(ReflectiveOperationException ex){
                LoggerFactory.getLogger("MCStudio/Cookery").error("Native wok operation failed",ex);
            }
        }
    }
}

package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.*;
import com.pockyl.diegesis.api.station.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.lang.reflect.Method;
import org.slf4j.LoggerFactory;

/**
 * Native chopping-board operations: no synthetic recipe or duplicated output.
 * The two temporary handoff slots are returned on close by Diegesis.
 * Only the upstream board owns food that has been accepted.
 */
public final class CookeryWorkstations {
    private static final String NS="kaleidoscope_cookery";
    private static final SlotRef FOOD=SlotRef.of("food"), KNIFE=SlotRef.of("knife");
    private static final TagKey<net.minecraft.world.item.Item> KNIVES=TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath(NS,"kitchen_knife"));
    private static final StationSchema BOARD=StationSchema.builder()
        .slots("food",1,SlotRules.DEFAULT)
        .slots("knife",1,SlotRules.DEFAULT.maxStack(1).accepts(s->s.is(KNIVES)))
        .control("cut_serial",ControlSpec.stepped(0,100000,100000,0).locked())
        .control("native_cut_count",ControlSpec.stepped(0,1024,1024,0).locked())
        .control("native_cut_max",ControlSpec.stepped(0,1024,1024,0).locked())
        .control("native_strike_index",ControlSpec.stepped(0,1024,1024,0).locked())
        .control("cut",ControlSpec.button()).control("retrieve",ControlSpec.button()).build();
    private CookeryWorkstations(){}
    static void register(){
        Diegesis.station(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_board"))
            .blocks(()->BuiltInRegistries.BLOCK.stream().filter(b->BuiltInRegistries.BLOCK.getKey(b).toString().equals(NS+":chopping_board")).toList())
            .orientation(StationType.Orientation.BLOCK).schema(BOARD)
            .openWhen((p,pos,state)->!p.isShiftKeyDown()&&BoardApi.of(p.level().getBlockEntity(pos))!=null)
            .logic(ctx->new BoardLogic()).leaveWhenHurt().register();
    }
    private record BoardApi(Method put,Method cut,Method take,Method current,Method max) {
        static BoardApi of(BlockEntity entity){
            if(entity==null)return null;
            try{
                Class<?> c=entity.getClass();
                return new BoardApi(c.getMethod("onPutItem",Level.class,LivingEntity.class,ItemStack.class),
                    c.getMethod("onCutItem",Level.class,LivingEntity.class,ItemStack.class),
                    c.getMethod("onTakeOut",Level.class,LivingEntity.class),
                    c.getMethod("getCurrentCutCount"),c.getMethod("getMaxCutCount"));
            }catch(ReflectiveOperationException ex){return null;}
        }
    }
    private static final class BoardLogic implements StationLogic {
        private boolean transferring;
        private long lastCut=-1000;
        private int serial;
        private Player operator(StationContext ctx){return ctx.users().stream().findFirst().orElse(null);}
        private void syncCut(StationContext ctx,BlockEntity entity,BoardApi api) throws ReflectiveOperationException {
            ctx.state().setControl("native_cut_count",Math.min(1024,((Number)api.current().invoke(entity)).intValue()));
            ctx.state().setControl("native_cut_max",Math.min(1024,((Number)api.max().invoke(entity)).intValue()));
        }
        @Override public void onOpen(StationContext ctx,Player player){
            var entity=ctx.blockEntity();var api=BoardApi.of(entity);
            if(api!=null&&!ctx.isClientSide())try{syncCut(ctx,entity,api);}
            catch(ReflectiveOperationException ex){LoggerFactory.getLogger("MCStudio/Cookery").error("Native board state sync failed",ex);}
        }
        @Override public void onSlotChanged(StationContext ctx,SlotRef slot){
            if(!FOOD.equals(slot)||transferring||ctx.isClientSide())return;
            var entity=ctx.blockEntity();var api=BoardApi.of(entity);Player player=operator(ctx);
            if(api==null||player==null)return;
            ItemStack source=ctx.state().getItem(FOOD);
            if(source.isEmpty())return;
            ItemStack copy=source.copy();
            transferring=true;
            try{
                if(Boolean.TRUE.equals(api.put().invoke(entity,ctx.level(),player,copy))){
                    ctx.state().setItem(FOOD,copy);syncCut(ctx,entity,api);entity.setChanged();
                }
            }catch(ReflectiveOperationException ex){
                LoggerFactory.getLogger("MCStudio/Cookery").error("Native board insertion failed",ex);
            }finally{transferring=false;}
        }
        @Override public void onButton(StationContext ctx,Player player,String control){
            if(ctx.isClientSide())return;
            var entity=ctx.blockEntity();var api=BoardApi.of(entity);
            if(api==null)return;
            try{
                if(control.equals("cut")){
                    long now=ctx.level().getGameTime();
                    if(now-lastCut<5)return;
                    ItemStack knife=ctx.state().getItem(KNIFE);
                    int current=((Number)api.current().invoke(entity)).intValue();
                    int max=((Number)api.max().invoke(entity)).intValue();
                    if(max>0&&(current>=max||!knife.isEmpty()&&knife.is(KNIVES))){
                        ItemStack copy=knife.copy();
                        if(Boolean.TRUE.equals(api.cut().invoke(entity,ctx.level(),player,copy))){
                            lastCut=now;
                            if(current<max){
                                ctx.state().setControl("native_strike_index",Math.min(1024,current));
                                ctx.state().setControl("cut_serial",++serial%100001);
                                if(ctx.level().random.nextDouble()<0.25)
                                    copy.hurtAndBreak(1,player,net.minecraft.world.entity.EquipmentSlot.MAINHAND);
                            }
                            ctx.state().setItem(KNIFE,copy);
                            syncCut(ctx,entity,api);entity.setChanged();
                        }
                    }
                }else if(control.equals("retrieve")){
                    api.take().invoke(entity,ctx.level(),player);syncCut(ctx,entity,api);entity.setChanged();
                }
            }catch(ReflectiveOperationException ex){
                LoggerFactory.getLogger("MCStudio/Cookery").error("Native board action failed",ex);
            }
        }
    }
}

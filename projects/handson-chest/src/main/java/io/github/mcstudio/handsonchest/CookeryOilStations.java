package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.items.IItemHandler;
import java.util.List;

/** Two real oil containers; the native oil pot capability and basin's registered
 * oil_count property remain authoritative. No copied inventory or simulated output. */
final class CookeryOilStations {
    private static final String NS="kaleidoscope_cookery";
    private static final StationSchema SCHEMA=StationSchema.builder().build();
    private CookeryOilStations(){}
    static void register(){
        for(String name:List.of("oil_pot","enamel_basin")){
            var builder=Diegesis.station(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_"+name))
                .blocks(()->BuiltInRegistries.BLOCK.stream().filter(b->BuiltInRegistries.BLOCK.getKey(b).toString().equals(NS+":"+name)).toList())
                .orientation(name.equals("enamel_basin")?StationType.Orientation.FIXED:StationType.Orientation.BLOCK)
                .schema(SCHEMA).openWhen((p,pos,state)->!p.isShiftKeyDown())
                .logic(ctx->new Logic(name)).leaveWhenHurt();
            if(name.equals("enamel_basin"))builder.hidesBlock();
            builder.register();
        }
    }
    private static final class Logic implements StationLogic{
        private final String name;
        private long last=-1000;
        Logic(String name){this.name=name;}
        @Override public void onCustomAction(StationContext ctx,Player p,String action,CompoundTag data){
            if(ctx.isClientSide()||!ctx.users().contains(p)||ctx.level().getGameTime()-last<4)return;
            var l=ctx.level();var pos=ctx.pos();var state=l.getBlockState(pos);
            if(!BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(NS+":"+name))return;
            ItemStack held=p.inventoryMenu.getCarried();
            last=l.getGameTime();
            try{
                if(name.equals("oil_pot")){
                    var be=l.getBlockEntity(pos);if(be==null)return;
                    if(!(be.getClass().getMethod("createHandler").invoke(be) instanceof IItemHandler handler))return;
                    if(action.equals("use")&&!held.isEmpty()){
                        ItemStack remaining=handler.insertItem(0,held.copy(),false);
                        if(remaining.getCount()==held.getCount())return;
                        p.inventoryMenu.setCarried(remaining);
                    }else if(action.equals("take")&&held.isEmpty()){
                        ItemStack oil=handler.extractItem(0,64,false);
                        if(oil.isEmpty())return;
                        p.inventoryMenu.setCarried(oil);
                    }else return;
                    l.playSound(null,pos,SoundEvents.LANTERN_HIT,SoundSource.BLOCKS,1,.8F);
                }else{
                    var lid=NativeProperties.bool(state,"has_lid");if(lid==null)return;
                    if(action.equals("lid")&&held.isEmpty()){
                        l.setBlockAndUpdate(pos,state.setValue(lid,!state.getValue(lid)));
                        l.playSound(null,pos,SoundEvents.LANTERN_BREAK,SoundSource.BLOCKS,.8F,.8F);
                        return;
                    }
                    if(!action.equals("use")||held.isEmpty()||state.getValue(lid))return;
                    IntegerProperty count=null;
                    for(var property:state.getProperties())if(property instanceof IntegerProperty i&&i.getName().equals("oil_count"))count=i;
                    if(count==null)return;
                    int oil=state.getValue(count);
                    if(BuiltInRegistries.ITEM.getKey(held.getItem()).toString().equals(NS+":oil")){
                        int add=Math.min(32-oil,held.getCount());if(add<=0)return;
                        held.shrink(add);l.setBlockAndUpdate(pos,state.setValue(count,oil+add));
                    }else if(held.is(TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath(NS,"kitchen_shovels")))){
                        Class<?> shovel=Class.forName("com.github.ysbbbbbb.kaleidoscopecookery.item.KitchenShovelItem");
                        boolean full=Boolean.TRUE.equals(shovel.getMethod("hasOil",ItemStack.class).invoke(null,held));
                        if(full?oil>=32:oil<=0)return;
                        shovel.getMethod("setHasOil",ItemStack.class,boolean.class).invoke(null,held,!full);
                        l.setBlockAndUpdate(pos,state.setValue(count,oil+(full?1:-1)));
                    }else return;
                    p.inventoryMenu.setCarried(held.isEmpty()?ItemStack.EMPTY:held);
                    l.playSound(null,pos,SoundEvents.HONEY_BLOCK_BREAK,SoundSource.BLOCKS,.8F,.9F);
                }
                p.getInventory().setChanged();
            }catch(ReflectiveOperationException e){org.slf4j.LoggerFactory.getLogger("MCStudio/Cookery").error("Oil station action failed",e);}
        }
    }
}

package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.station.*;
import com.pockyl.diegesis.api.state.StationSchema;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.List;

/** Native utility block actions; never replace their inventories or recipe clocks. */
final class CookeryUtilityStations {
    static void register(){
        for(String name:List.of("kitchenware_racks","kitchen_shelf","shawarma_spit","trash_can")){
            Diegesis.station(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_"+name))
                .blocks(()->BuiltInRegistries.BLOCK.stream().filter(b->BuiltInRegistries.BLOCK.getKey(b).toString().equals("kaleidoscope_cookery:"+name)).toList())
                .when(s->!name.equals("shawarma_spit")||s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER)
                .orientation(StationType.Orientation.BLOCK).schema(StationSchema.builder().build())
                .openWhen((p,pos,state)->!p.isShiftKeyDown()&&p.getMainHandItem().isEmpty())
                .logic(c->new Logic(name)).leaveWhenHurt().register();
        }
    }
    private static final class Logic implements StationLogic {
        private final String name;
        private long last=-1000;
        Logic(String name){this.name=name;}
        @Override public void onCustomAction(StationContext c,Player p,String action,CompoundTag data){
            if(c.isClientSide()||!c.users().contains(p)||!p.getMainHandItem().isEmpty()||c.level().getGameTime()-last<4)return;
            var pos=c.pos();
            if(name.equals("shawarma_spit")&&action.equals("upper"))pos=pos.above();
            var state=c.level().getBlockState(pos);var be=c.level().getBlockEntity(pos);
            if(be==null||!BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("kaleidoscope_cookery:"+name))return;
            ItemStack held=p.inventoryMenu.getCarried();last=c.level().getGameTime();
            try{
                switch(name){
                    case "kitchenware_racks" -> {
                        if(!action.equals("left")&&!action.equals("right"))return;
                        be.getClass().getMethod("onClick",LivingEntity.class,ItemStack.class,boolean.class).invoke(be,p,held,action.equals("left"));
                    }
                    case "kitchen_shelf" -> {
                        if(!action.equals("shelf"))return;
                        p.inventoryMenu.setCarried(ItemStack.EMPTY);
                        p.setItemInHand(InteractionHand.MAIN_HAND,held);
                        try{be.getClass().getMethod("interact",LivingEntity.class,boolean.class).invoke(be,p,data.getBoolean("all"));}
                        finally{held=p.getMainHandItem();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);}
                    }
                    case "shawarma_spit" -> {
                        if(!action.equals("lower")&&!action.equals("upper"))return;
                        if(held.isEmpty())be.getClass().getMethod("onTakeCookedItem",Level.class,LivingEntity.class).invoke(be,c.level(),p);
                        else be.getClass().getMethod("onPutCookingItem",Level.class,ItemStack.class).invoke(be,c.level(),held);
                    }
                    case "trash_can" -> {
                        if(action.equals("discard")&&!held.isEmpty())be.getClass().getMethod("putItem",ItemStack.class).invoke(be,held);
                        else if(action.equals("recover")&&held.isEmpty())be.getClass().getMethod("withdrawItem",LivingEntity.class).invoke(be,p);
                        else return;
                    }
                    default -> {return;}
                }
                p.inventoryMenu.setCarried(held.isEmpty()?ItemStack.EMPTY:held);
                p.getInventory().setChanged();be.setChanged();
            }catch(ReflectiveOperationException e){org.slf4j.LoggerFactory.getLogger("MCStudio/Cookery").error("Native utility action failed: "+name,e);}
        }
    }
    private CookeryUtilityStations(){}
}

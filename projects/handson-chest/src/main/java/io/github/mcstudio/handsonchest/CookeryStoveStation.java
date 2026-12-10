package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.station.*;
import com.pockyl.diegesis.api.state.StationSchema;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Delegate the actual tool consumption, ignition, particles and sound to Cookery. */
final class CookeryStoveStation {
    static void register(){
        Diegesis.station(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,"cookery_stove"))
            .blocks(()->BuiltInRegistries.BLOCK.stream().filter(b->BuiltInRegistries.BLOCK.getKey(b).toString().equals("kaleidoscope_cookery:stove")).toList())
            .orientation(StationType.Orientation.BLOCK).schema(StationSchema.builder().build())
            .openWhen((p,pos,state)->!p.isShiftKeyDown()&&p.getMainHandItem().isEmpty())
            .logic(ctx->new StationLogic(){
                @Override public void onCustomAction(StationContext c,Player p,String action,CompoundTag data){
                    if(c.isClientSide()||!c.users().contains(p)||!action.equals("use")||!p.getMainHandItem().isEmpty())return;
                    BlockState state=c.level().getBlockState(c.pos());
                    if(!BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("kaleidoscope_cookery:stove"))return;
                    ItemStack tool=p.inventoryMenu.getCarried();
                    if(tool.isEmpty())return;
                    try{
                        var method=state.getBlock().getClass().getMethod("useItemOn",ItemStack.class,BlockState.class,Level.class,BlockPos.class,Player.class,InteractionHand.class,BlockHitResult.class);
                        // Move, never duplicate, the carried tool into the empty selected hand.
                        p.inventoryMenu.setCarried(ItemStack.EMPTY);
                        p.setItemInHand(InteractionHand.MAIN_HAND,tool);
                        try{
                            method.invoke(state.getBlock(),tool,state,c.level(),c.pos(),p,InteractionHand.MAIN_HAND,
                                new BlockHitResult(Vec3.atCenterOf(c.pos()),state.getValue(BlockStateProperties.HORIZONTAL_FACING),c.pos(),false));
                        }finally{
                            ItemStack remaining=p.getMainHandItem();
                            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                            p.inventoryMenu.setCarried(remaining);
                            p.getInventory().setChanged();
                        }
                    }catch(ReflectiveOperationException e){org.slf4j.LoggerFactory.getLogger("MCStudio/Cookery").error("Native stove action failed",e);}
                }
            }).leaveWhenHurt().register();
    }
    private CookeryStoveStation(){}
}

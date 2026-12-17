package dev.realwalkers;

import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

/** Opt-in witness for a running NeoForge server. Does not choose positions or start a server. */
public final class SeatIconPlinthNativeTest {
    private SeatIconPlinthNativeTest(){}
    public static void check(ServerPlayer p,BlockPos empty){
        ServerLevel level=p.serverLevel();
        need(level.getServer().isSameThread()&&level.hasChunkAt(empty)&&level.isEmptyBlock(empty),"loaded, vacant test position");
        need(!p.isSpectator(),"test actor not spectator");
        var oldHand=p.getMainHandItem();var oldOff=p.getOffhandItem();boolean oldShift=p.isShiftKeyDown();
        var state=SeatIconPlinth.BLOCK.defaultBlockState();
        var hit=new BlockHitResult(empty.getCenter(),Direction.UP,empty,false);
        try{
            need(level.setBlock(empty,state,Block.UPDATE_ALL),"placed native plinth");
            SeatIconPlinth.BLOCK.setPlacedBy(level,empty,state,p,ItemStack.EMPTY);
            var b=(SeatIconPlinth.Icon)level.getBlockEntity(empty);
            var offered=new ItemStack(Items.WHEAT,7);
            offered.set(DataComponents.CUSTOM_NAME,Component.literal("must not persist"));
            p.setItemInHand(InteractionHand.MAIN_HAND,offered);
            SeatIconPlinth.BLOCK.useItemOn(p.getMainHandItem(),state,level,empty,p,InteractionHand.MAIN_HAND,hit);
            need(p.getMainHandItem().getCount()==7&&b.graphic.is(Items.WHEAT)&&b.graphic.getCount()==1,"real item unchanged; graphic set");
            need(!b.graphic.has(DataComponents.CUSTOM_NAME),"graphic has no copied text");
            var copy=new SeatIconPlinth.Icon(empty,state);
            copy.loadAdditional(b.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
            need(copy.graphic.is(Items.WHEAT)&&copy.editable(p),"saved icon and owner deserialize");
            need(!b.getUpdateTag(level.registryAccess()).hasUUID("Owner"),"client doesn't receive owner UUID");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            p.setShiftKeyDown(true);
            SeatIconPlinth.BLOCK.useWithoutItem(state,level,empty,p,hit);
            need(b.graphic.isEmpty(),"crouch empty hand clears");
            level.setBlock(empty,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            need(SeatIconPlinth.placeHall(level,empty,Direction.NORTH,new ItemStack(Items.BOOK)),"hall server registration");
            b=(SeatIconPlinth.Icon)level.getBlockEntity(empty);
            p.setShiftKeyDown(false);
            p.setItemInHand(InteractionHand.MAIN_HAND,offered);
            SeatIconPlinth.BLOCK.useItemOn(p.getMainHandItem(),state,level,empty,p,InteractionHand.MAIN_HAND,hit);
            need(b.graphic.is(Items.BOOK)&&p.getMainHandItem().getCount()==7,"hall rejects ordinary overwrite");
            System.out.println("GODONE_PLINTH_NATIVE_PASS");
        }finally{
            if(level.getBlockState(empty).is(SeatIconPlinth.BLOCK))level.setBlock(empty,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            p.setItemInHand(InteractionHand.MAIN_HAND,oldHand);p.setItemInHand(InteractionHand.OFF_HAND,oldOff);p.setShiftKeyDown(oldShift);
        }
    }
    private static void need(boolean ok,String stage){if(!ok)throw new AssertionError(stage);}
}

package dev.realwalkers.camp;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Authentic, reversible placement of a held native campfire. Never overwrites terrain or other items. */
public final class NativeCampfirePlacement {
    private static final String OWNER="GodoneCampPlacedBy";
    private NativeCampfirePlacement() {}

    public static boolean place(ServerLevel level,LivingEntity actor,InteractionHand hand,BlockPos floorAir,
                                Direction towardSite) {
        if(actor.level()!=level||!actor.isAlive()||actor.isSleeping()||!towardSite.getAxis().isHorizontal()
                ||actor.distanceToSqr(Vec3.atCenterOf(floorAir))>9
                ||!level.hasChunkAt(floorAir)||level.isOutsideBuildHeight(floorAir.below())
                ||!level.getWorldBorder().isWithinBounds(floorAir)
                ||!level.getBlockState(floorAir).isAir()||!level.getFluidState(floorAir).isEmpty()
                ||!level.getBlockState(floorAir.below()).isFaceSturdy(level,floorAir.below(),Direction.UP)
                ||!level.getEntities(actor,new AABB(floorAir)).isEmpty()
                ||actor.getBoundingBox().intersects(new AABB(floorAir)))return false;
        var stack=actor.getItemInHand(hand);
        if (stack.isEmpty()||!(stack.getItem() instanceof BlockItem item)||!(item.getBlock() instanceof CampfireBlock))
            return false;
        var context=new DirectionalPlaceContext(level,floorAir,towardSite,stack,Direction.UP);
        if(!context.getClickedPos().equals(floorAir)||!item.place(context).consumesAction())return false;
        if(level.getBlockEntity(floorAir) instanceof CampfireBlockEntity fire){
            fire.getPersistentData().putUUID(OWNER,actor.getUUID());
            fire.setChanged();
        }
        actor.swing(hand,true);
        return true;
    }

    public static boolean owns(ServerLevel level,LivingEntity actor,BlockPos pos) {
        return level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof CampfireBlockEntity fire
            &&fire.getPersistentData().hasUUID(OWNER)&&fire.getPersistentData().getUUID(OWNER).equals(actor.getUUID());
    }

    /** Leave fuel in place if someone put food on it; never delete somebody else's contents. */
    public static boolean finish(ServerLevel level,LivingEntity actor,BlockPos pos){
        if(!owns(level,actor,pos))return false;
        var fire=(CampfireBlockEntity)level.getBlockEntity(pos);
        if(fire==null||fire.getItems().stream().anyMatch(item->!item.isEmpty()))return false;
        var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof CampfireBlock)||!state.getValue(CampfireBlock.LIT))return false;
        fire.dowse();
        return level.setBlockAndUpdate(pos,state.setValue(CampfireBlock.LIT,false));
    }
}

package dev.realwalkers.work;

import com.mojang.brigadier.context.CommandContext;
import dev.realwalkers.Walker;
import dev.realwalkers.Walkers;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid="realwalkers")
public final class WalkerChestRuntimeQa {
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("realwalkers_chest_qa");
    private static int blocked(CommandSourceStack source,String reason) {
        LOG.warn("WALKER_CHEST_QA BLOCKED {}",reason);
        source.sendFailure(Component.literal("WALKER_CHEST_QA BLOCKED "+reason));
        return 0;
    }
    @SubscribeEvent public static void register(RegisterCommandsEvent event){
        if(Boolean.getBoolean("realwalkers.workerChestQA"))
            event.getDispatcher().register(Commands.literal("walkerchestqa").requires(s->s.hasPermission(2)).executes(WalkerChestRuntimeQa::test));
    }
    private static int test(CommandContext<CommandSourceStack> command){
        var source=command.getSource();var player=source.getPlayer();
        if(player==null)return blocked(source,"requires player");
        var world=player.serverLevel();BlockPos origin=player.blockPosition();
        BlockPos chestPos=origin.east(2);
        if(!world.hasChunkAt(chestPos)||!world.isEmptyBlock(chestPos)||!world.isEmptyBlock(chestPos.above()))
            return blocked(source,"test space unloaded or occupied at "+chestPos);
        Walker npc=Walkers.TYPE.get().create(world);
        if(npc==null)return blocked(source,"walker entity unavailable");
        npc.moveTo(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0f,0f);
        npc.setNoAi(true);
        if(!world.addFreshEntity(npc))return blocked(source,"walker could not be spawned");
        try{
            require(world.setBlockAndUpdate(chestPos,Blocks.CHEST.defaultBlockState()),"place fixture");
            var chest=(ChestBlockEntity)world.getBlockEntity(chestPos);
            chest.setItem(0,new ItemStack(Items.IRON_INGOT,12));
            var backpack=((WorkerInventory)(Object)npc).realwalkersWorkInventory();
            VanillaWorkstations.Permission job=(actor,level,block,way)->actor==npc&&level==world&&block.equals(chestPos);
            var denied=VanillaWorkstations.chest(npc,chestPos,VanillaWorkstations.Direction.TAKE,0,5,(a,l,b,d)->false);
            require(denied.failure()==VanillaWorkstations.Failure.FORBIDDEN&&chest.getItem(0).getCount()==12,"permission");
            var took=VanillaWorkstations.chest(npc,chestPos,VanillaWorkstations.Direction.TAKE,0,5,job);
            require(took.moved()==5&&chest.getItem(0).getCount()==7&&backpack.getItem(0).getCount()==5,"take");
            var stored=VanillaWorkstations.chest(npc,chestPos,VanillaWorkstations.Direction.STORE,0,2,job);
            require(stored.moved()==2&&chest.getItem(0).getCount()==9&&backpack.getItem(0).getCount()==3,"store");
            var packed=npc.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            Walker reloaded=Walkers.TYPE.get().create(world);
            reloaded.load(packed);
            require(((WorkerInventory)(Object)reloaded).realwalkersWorkInventory().getItem(0).getCount()==3,"persistence");
            LOG.info("WALKER_CHEST_QA PASS permission take=5 store=2 chest=9 npc=3 saveReload=3");
            source.sendSuccess(()->Component.literal("WALKER_CHEST_QA PASS permission take=5 store=2 chest=9 npc=3 saveReload=3"),false);
            return 1;
        }catch(RuntimeException error){
            LOG.error("WALKER_CHEST_QA FAIL",error);
            source.sendFailure(Component.literal("WALKER_CHEST_QA FAIL "+error));
            return 0;
        }finally{
            npc.discard();
            world.removeBlock(chestPos,false);
        }
    }
    private static void require(boolean truth,String label){if(!truth)throw new IllegalStateException(label);}
}

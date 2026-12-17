package dev.realwalkers;

import angelgate.Gate;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** The council's actual block and read-only window onto its real law ledger. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public final class DivineStatuteBook extends Block {
    static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("realwalkers","divine_statute_book");
    static DivineStatuteBook BLOCK;
    private static final VoxelShape BOOK=Block.box(3,0,4,13,4,12);

    private DivineStatuteBook(Properties p){super(p);}
    @SubscribeEvent public static void register(RegisterEvent e){
        e.register(Registries.BLOCK,ID,()->BLOCK=new DivineStatuteBook(Properties.of()
            .strength(-1,3_600_000).noOcclusion().noLootTable().sound(SoundType.WOOD)));
    }

    static BlockPos anchor(BlockPos hall){return DivineGallery.tableCenter(hall).above();}
    static boolean ensure(ServerLevel world,BlockPos hall){
        if(BLOCK==null||hall==null||!world.getServer().isSameThread()||!world.dimension().equals(Gate.HEAVEN))return false;
        var at=anchor(hall);
        if(world.isOutsideBuildHeight(at)||!world.hasChunkAt(at))return false;
        var existing=world.getBlockState(at);
        if(existing.is(BLOCK))return true;
        if(!existing.isAir()||!world.getBlockState(at.below()).is(DivineMeeting.cloud().getBlock()))return false;
        return world.setBlock(at,BLOCK.defaultBlockState(),Block.UPDATE_ALL);
    }

    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return BOOK;}

    @Override protected InteractionResult useWithoutItem(BlockState s,Level level,BlockPos p,Player actor,BlockHitResult hit){
        if(level.isClientSide())return InteractionResult.SUCCESS;
        if(level instanceof ServerLevel world&&actor instanceof ServerPlayer player&&world.dimension().equals(Gate.HEAVEN)){
            var meeting=DivineMeeting.get(world.getServer());
            if(meeting.hall!=null&&p.equals(anchor(meeting.hall)))
                DivineStatuteBookPacket.send(player,pages(DivineLawCouncil.get(world.getServer()).laws));
        }
        return InteractionResult.CONSUME;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player actor,InteractionHand hand,BlockHitResult hit){
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    static List<String> pages(List<DivineLawCouncil.Law> laws){
        var pages=new ArrayList<String>();
        pages.add("神明议会法典\n\n议事常规\n天使神任主席。主桌另设 "+(DivineGallery.SPEAKER_RANKS-1)+" 个席位，按综合影响力入席。\n\n主桌轮流发言、提出议案。出席旁听席的代理人可投票，不发言、不提案。");
        pages.add("表决门槛\n\n提案者不参与本案投票。其余有权席位中，赞成数必须严格过半；弃权或未投票不会降低通过门槛。\n\n下列只列已通过条文。文字条文仅作记录，不会自动执行。");
        pages.add("条文与执行\n\n自由文字不会改变世界。只有已通过的结构化规则才可能影响对应对象和范围；后来的规则可覆盖较早的规则。此书展示通过时的记录。");
        if(laws.isEmpty())pages.add("已通过条文\n\n目前没有已通过的议案。");
        int number=0;
        for(var law:laws){
            String heading="第 "+(++number)+" 条\n"+(law.rule()==null?"仅记录":"种群规则 · 已通过");
            String count="赞成 "+law.forVotes()+" / "+law.entitled()+"\n反对 "+law.votesAgainst()+" · 弃权 "+law.abstained();
            String title=law.rule()==null?law.title():law.rule().preview();
            int n=title.codePointCount(0,title.length());
            if(n<=65)pages.add(heading+"\n\n"+title+"\n\n"+count);
            else{
                int split=title.offsetByCodePoints(0,65);
                pages.add(heading+"\n\n"+title.substring(0,split));
                pages.add("第 "+number+" 条（续）\n\n"+title.substring(split)+"\n\n"+count);
            }
        }
        return List.copyOf(pages);
    }

    @EventBusSubscriber(modid="realwalkers")
    public static final class HallRegistration {
        @SubscribeEvent public static void tick(ServerTickEvent.Post event){
            var server=event.getServer();
            if(server.getTickCount()%100!=0)return;
            var heaven=server.getLevel(Gate.HEAVEN);
            if(heaven==null)return;
            var meeting=DivineMeeting.get(server);
            if(meeting.layoutVersion>=4&&!meeting.failedRoom)ensure(heaven,meeting.hall);
        }
    }
}

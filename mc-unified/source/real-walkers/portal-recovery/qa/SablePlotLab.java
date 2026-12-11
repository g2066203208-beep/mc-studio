package dev.cloudwindow;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import angelgate.Gate;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;
import org.slf4j.LoggerFactory;

@EventBusSubscriber(modid="realwalkers")
public final class SablePlotLab {
    static final org.slf4j.Logger LOG=LoggerFactory.getLogger("sable_plot_qa");
    static ServerSubLevel source, blocker;
    static int checkTick;
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        if(!Boolean.getBoolean("nativecloud.sableDraftQa"))return;
        e.getDispatcher().register(Commands.literal("sabledraftlab").requires(c->c.hasPermission(2)).executes(c->{
            var server=c.getSource().getServer();if(source!=null)return 0;
            try{
                source=craft(Objects.requireNonNull(server.getLevel(Gate.HEAVEN)),new BlockPos(21,121,21),true);
                blocker=craft(server.overworld(),new BlockPos(25,145,25),false);
                checkTick=server.getTickCount()+8;
                LOG.info("SABLE_DRAFT_FIXTURE assembled real source and blocking destination craft");
                return 1;
            }catch(Throwable t){LOG.error("SABLE_DRAFT_FIXTURE_FAILED",t);return 0;}
        }));
    }
    static ServerSubLevel craft(ServerLevel l,BlockPos anchor,boolean barrel){
        var points=new ArrayList<BlockPos>();
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)points.add(anchor.offset(x,0,z));
        if(barrel)points.add(anchor.above());
        for(var p:points){l.getChunkAt(p);if(!l.getBlockState(p).isAir())throw new IllegalStateException("fixture already occupied");}
        for(var p:points)l.setBlockAndUpdate(p,p.equals(anchor.above())?Blocks.BARREL.defaultBlockState():Blocks.OAK_PLANKS.defaultBlockState());
        if(barrel)((BarrelBlockEntity)l.getBlockEntity(anchor.above())).setItem(0,new ItemStack(Items.AMETHYST_SHARD,17));
        return SubLevelAssemblyHelper.assembleBlocks(l,anchor,points,BoundingBox3i.from(points));
    }
    static SablePlotDraft.Space snapshot(ServerLevel l){
        var c=SubLevelContainer.getContainer(l);var a=c.getOrigin();
        return new SablePlotDraft.Space(a.x,a.y,c.getLogSideLength(),c.getLogPlotSize(),c.getOccupancy());
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(checkTick==0||e.getServer().getTickCount()<checkTick)return;checkTick=0;
        try{
            var from=source.getLevel();var to=blocker.getLevel();
            var c1=SubLevelContainer.getContainer(from);var c2=SubLevelContainer.getContainer(to);
            var rigid=RigidBodyHandle.of(source);
            rigid.addLinearAndAngularVelocity(new Vector3d(.42,.31,-.17),new Vector3d(.18,.04,.12));
            var raw=SubLevelSerializer.toData(source,List.of()).fullTag();
            var before=raw.copy();
            var beforeOccupied=(java.util.BitSet)c2.getOccupancy().clone();
            int beforeCount=c2.getAllSubLevels().size();
            var s=snapshot(from);var d=snapshot(to);
            var ticket=SablePlotDraft.prepare(raw,s,d,c2.getSubLevel(source.getUniqueId())!=null,0,192,0);
            var moved=ticket.tag();
            int cargo=0;
            var mapping=moved.getCompound("plot").getCompound("chunks");
            for(String k:mapping.getAllKeys()){
                var rows=mapping.getCompound(k).getList("block_entities",10);
                for(int i=0;i<rows.size();i++){
                    var t=rows.getCompound(i);
                    if(t.getString("id").equals("minecraft:barrel"))cargo=t.getList("Items",10).getCompound(0).getInt("count");
                }
            }
            boolean sourceAlone=c1.getSubLevel(source.getUniqueId())==source&&c2.getSubLevel(source.getUniqueId())==null;
            boolean targetUnchanged=c2.getOccupancy().equals(beforeOccupied)&&beforeCount==c2.getAllSubLevels().size();
            boolean motionCopied=raw.contains("linear_velocity")&&raw.contains("angular_velocity")&&
                raw.get("linear_velocity").equals(moved.get("linear_velocity"))&&raw.get("angular_velocity").equals(moved.get("angular_velocity"));
            LOG.info("SABLE_DRAFT_RESULT barrel={} sameUUID={} sourceAlone={} destinationUnchanged={} sourceTagUnchanged={} destinationSlot={},{} slotFree={} physicalVelocityCopied={}",
                cargo,ticket.craft().equals(source.getUniqueId()),sourceAlone,targetUnchanged,raw.equals(before),ticket.targetPlotX(),ticket.targetPlotZ(),ticket.stillFree(snapshot(to),false),motionCopied);
            if(cargo!=17||!sourceAlone||!targetUnchanged||!raw.equals(before)||!motionCopied)throw new IllegalStateException("preflight invariant failed");
        }catch(Throwable t){LOG.error("SABLE_DRAFT_FIXTURE_FAILED",t);}
    }
}

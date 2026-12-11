package dev.cloudwindow;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

@EventBusSubscriber(modid="realwalkers")
public final class SableSpanLab {
    static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("sable_span_qa");
    static ServerSubLevel craft;
    static ServerLevel other;
    static int expires,sharedFrames;
    static List<BlockPos> blocks=List.of();
    static boolean before;
    static final ShipPortalSpan.Aperture FLOOR=new ShipPortalSpan.Aperture(ShipPortalSpan.Axis.Y,127.5,-1,
        new ShipPortalSpan.V(0,192,0));
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        if(!Boolean.getBoolean("nativecloud.sableSpanQa"))return;
        e.getDispatcher().register(Commands.literal("sablespanlab").requires(c->c.hasPermission(2)).executes(c->{
            if(craft!=null)return 0;
            try{
                var server=c.getSource().getServer();
                var level=Objects.requireNonNull(server.getLevel(angelgate.Gate.HEAVEN));
                other=server.overworld();
                craft=SablePlotLab.craft(level,new BlockPos(22,133,22),true);
                var b=craft.getPlot().getBoundingBox();var local=new ArrayList<BlockPos>();
                for(int x=b.minX();x<=b.maxX();x++)for(int y=b.minY();y<=b.maxY();y++)for(int z=b.minZ();z<=b.maxZ();z++){
                    var p=new BlockPos(x,y,z);if(!level.getBlockState(p).isAir())local.add(p);
                }
                blocks=List.copyOf(local);
                if(blocks.size()!=10)throw new IllegalStateException("expected 9 deck blocks and 1 barrel");
                expires=server.getTickCount()+140;
                LOG.info("SABLE_SPAN_BEGIN original ship governed by native physics, hullBlocks={}",blocks.size());
                return 1;
            }catch(RuntimeException x){expires=0;LOG.error("SABLE_SPAN_FAIL",x);return 0;}
        }));
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(expires==0)return;
        if(e.getServer().getTickCount()>=expires){expires=0;LOG.error("SABLE_SPAN_FAIL no fully crossing hull sequence");return;}
        try{
            var pose=craft.logicalPose();
            var parts=new ArrayList<ShipPortalSpan.Box>();
            for(var b:blocks){
                Vector3d low=new Vector3d(Double.POSITIVE_INFINITY),high=new Vector3d(Double.NEGATIVE_INFINITY);
                for(int x=0;x<2;x++)for(int y=0;y<2;y++)for(int z=0;z<2;z++){
                    var p=pose.transformPosition(new Vector3d(b.getX()+x,b.getY()+y,b.getZ()+z));
                    low.min(p);high.max(p);
                }
                parts.add(new ShipPortalSpan.Box(new ShipPortalSpan.V(low.x,low.y,low.z),new ShipPortalSpan.V(high.x,high.y,high.z)));
            }
            var state=ShipPortalSpan.split(craft.getUniqueId(),parts,FLOOR);
            boolean one=SubLevelContainer.getContainer(craft.getLevel()).getSubLevel(state.owner())==craft
                &&SubLevelContainer.getContainer(other).getSubLevel(state.owner())==null;
            if(!one)throw new IllegalStateException("unexpected identity change in geometry probe");
            if(state.target().isEmpty())before=true;
            if(state.straddles()){
                sharedFrames++;
                LOG.info("SABLE_SPAN_OVERLAP tick={} fromParts={} toParts={} sourceIsOnlyPhysicsBody={} mayHandOff={}",
                    e.getServer().getTickCount(),state.source().size(),state.target().size(),one,state.mayHandOff());
            }
            if(state.mayHandOff()){
                expires=0;
                if(!before||sharedFrames<2)throw new IllegalStateException("did not observe sustained overlap");
                LOG.info("SABLE_SPAN_RESULT liveCrossing=true sharedTicks={} onePhysicsBody={} tailClear=true rendererInstalled=false collisionBridgeInstalled=false",sharedFrames,one);
            }
        }catch(RuntimeException x){expires=0;LOG.error("SABLE_SPAN_FAIL",x);}
    }
}

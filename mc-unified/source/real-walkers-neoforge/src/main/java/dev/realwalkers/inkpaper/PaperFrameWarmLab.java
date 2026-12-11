package dev.realwalkers.inkpaper;
import dev.cloudwindow.VerticalFrameChunks;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.UUID;

/** Opt-in test only: no handoff and no fake success on unloaded chunks. */
@EventBusSubscriber(modid="realwalkers")
public final class PaperFrameWarmLab {
    private static VerticalFrameChunks active;
    private static UUID uuid;
    private static boolean noted;
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        if(!Boolean.getBoolean("realwalkers.inkPaperFrameWarmQa"))return;
        e.getDispatcher().register(Commands.literal("inkframewarm").requires(c->c.hasPermission(2)).executes(c->{
            if(active!=null)return 0;
            var p=c.getSource().getPlayerOrException();
            var to=c.getSource().getServer().getLevel(PaperFrameRegistry.PAINTING);
            if(to==null||p.serverLevel()==to)return 0;
            uuid=p.getUUID();noted=false;
            active=new VerticalFrameChunks(p,to,p.blockPosition(),new BlockPos(0,-58,5),UUID.randomUUID());
            return 1;
        }));
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(active==null)return;
        var p=e.getServer().getPlayerList().getPlayer(uuid);
        if(p==null||!active.poll(p)){
            active.close();active=null;return;
        }
        if(!noted&&active.sent()==4){
            noted=true;
            org.slf4j.LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER FRAME_SENT realTargetChunks=4 stillSource={} noHandoff=true",p.serverLevel().dimension().location());
        }
    }
    private PaperFrameWarmLab(){}
}

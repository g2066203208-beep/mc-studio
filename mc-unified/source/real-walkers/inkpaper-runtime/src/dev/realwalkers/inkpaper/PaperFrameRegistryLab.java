package dev.realwalkers.inkpaper;

import dev.cloudwindow.WindowGeometry.Face;
import dev.cloudwindow.WindowGeometry.Opening;
import dev.cloudwindow.WindowGeometry.V;
import net.minecraft.commands.Commands;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Explicit one-save QA command; never opens or teleports through a test frame. */
@EventBusSubscriber(modid="realwalkers")
public final class PaperFrameRegistryLab {
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        if(!Boolean.getBoolean("realwalkers.inkPaperFrameRegistryQa"))return;
        e.getDispatcher().register(Commands.literal("inkframeqa").requires(c->c.hasPermission(2)).executes(c->{
            var server=c.getSource().getServer();var owner=c.getSource().getPlayerOrException().getUUID();
            if(server.getLevel(PaperFrameRegistry.PAINTING)==null)return 0;
            var id=UUID.nameUUIDFromBytes("realwalkers-test-frame".getBytes(StandardCharsets.UTF_8));
            var data=PaperFrameRegistry.get(server);
            var link=data.forOwner(id,owner);
            boolean created=false;
            if(link==null){
                var src=new PaperFrameRegistry.End(Level.OVERWORLD,new Opening(new V(20.5,152.2,18),Face.SOUTH,2,2.5));
                var dst=new PaperFrameRegistry.End(PaperFrameRegistry.PAINTING,new Opening(new V(.5,-57.8,5),Face.NORTH,2,2.5));
                link=new PaperFrameRegistry.Pair(id,owner,src,dst);created=data.add(link);
                if(!created)return 0;
            }
            server.overworld().getDataStorage().save();
            boolean ownerOnly=data.forOwner(id,owner)!=null&&data.forOwner(id,UUID.randomUUID())==null;
            org.slf4j.LoggerFactory.getLogger("ink_paper_qa").info("INK_PAPER FRAME_REGISTRY created={} ownerOnly={} loadedTarget={} teleportInvoked=false",created,
                ownerOnly,link.other(Level.OVERWORLD).dimension().equals(PaperFrameRegistry.PAINTING));
            return ownerOnly?1:0;
        }));
    }
    private PaperFrameRegistryLab(){}
}

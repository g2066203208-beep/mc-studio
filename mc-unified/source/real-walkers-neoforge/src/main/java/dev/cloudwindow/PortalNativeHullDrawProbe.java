package dev.cloudwindow;

import java.util.UUID;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Measures native, nonempty Sable command submission for the one server-authorized crossing. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class PortalNativeHullDrawProbe {
    private static final boolean ENABLED=Boolean.getBoolean("nativecloud.nativeHullDrawProbeQa");
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("portal_native_hull_draw");
    private static Flight flight;
    private static long frame;
    private static final class Flight {
        final UUID hull;
        final ResourceLocation source,target;
        final ClientPacketListener connection;
        final long armed=System.nanoTime();
        long destinationFrame=-1,recordFrame=-1;
        int submittedSections;
        boolean reportedFirst;
        Flight(UUID hull,ResourceLocation source,ResourceLocation target,ClientPacketListener connection){
            this.hull=hull;this.source=source;this.target=target;this.connection=connection;
        }
    }

    private PortalNativeHullDrawProbe(){}
    static void arm(UUID hull,ResourceLocation source,ResourceLocation target,ClientPacketListener connection){
        if(ENABLED)flight=new Flight(hull,source,target,connection);
    }
    @SubscribeEvent public static void beforeFrame(RenderFrameEvent.Pre event){
        if(!ENABLED)return;
        frame++;
        var f=flight;
        if(f==null)return;
        var mc=Minecraft.getInstance();
        if(mc.getConnection()!=f.connection||mc.level==null||System.nanoTime()-f.armed>3_000_000_000L){flight=null;return;}
        if(f.destinationFrame<0&&mc.level.dimension().location().equals(f.target)){
            f.destinationFrame=frame;
            LOG.info("PORTAL_NATIVE_HULL first destination render frame={} hull={}",frame,f.hull);
        }
    }
    public static void nativeSubmitted(ClientSubLevel ship,RenderType layer,int nativeCommands){
        if(!ENABLED||nativeCommands<=0||layer!=RenderType.solid())return;
        var f=flight;if(f==null||!f.hull.equals(ship.getUniqueId()))return;
        var mc=Minecraft.getInstance();
        if(mc.getConnection()!=f.connection||ship.getLevel()!=mc.level||!ship.getLevel().dimension().location().equals(f.target))return;
        if(f.destinationFrame<0)f.destinationFrame=frame;
        if(f.recordFrame!=frame){f.recordFrame=frame;f.submittedSections=0;}
        f.submittedSections+=nativeCommands;
        if(!f.reportedFirst){
            f.reportedFirst=true;
            LOG.info("PORTAL_NATIVE_HULL first real solid commands hull={} frameOffset={} elapsedMs={} commands={} backend={}",
                f.hull,frame-f.destinationFrame,(System.nanoTime()-f.armed)/1_000_000L,nativeCommands,ship.getRenderData().getClass().getSimpleName());
        }
    }
    @SubscribeEvent public static void afterFrame(RenderFrameEvent.Post event){
        var f=flight;
        if(!ENABLED||f==null||f.destinationFrame<0||frame-f.destinationFrame>12)return;
        LOG.info("PORTAL_NATIVE_HULL destinationFrameOffset={} nativeSolidCommands={}",
            frame-f.destinationFrame,f.recordFrame==frame?f.submittedSections:0);
    }
}

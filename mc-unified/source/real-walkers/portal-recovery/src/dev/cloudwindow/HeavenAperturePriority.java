package dev.cloudwindow;

import angelgate.Gate;
import angelgate.PortalBridge;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Server-only arbitration between the open descending aperture and the broad floor fallback. */
public final class HeavenAperturePriority {
    private static final boolean LAB=Boolean.getBoolean("nativecloud.aperturePriorityLab");
    private static final Logger LOG=LoggerFactory.getLogger("native_cloud_aperture_priority");
    private static final Map<ServerLevel,Map<UUID,Lease>> OPEN=new WeakHashMap<>();
    private static final long LIFE_TICKS=232L; // Gate closes normally after 230 ticks.
    private record Lease(double x,double y,double z,long until){}
    private HeavenAperturePriority(){}

    public static Runnable wrap(PortalBridge.Aperture opening,Runnable cleanup){
        if(!LAB||cleanup==null||!opening.source().dimension().equals(Gate.HEAVEN)
            ||!opening.dimension().equals(Level.OVERWORLD))return cleanup;
        var source=opening.source();
        var center=opening.origin();
        var lease=new Lease(center.x,center.y,center.z,source.getGameTime()+LIFE_TICKS);
        var keys=OPEN.computeIfAbsent(source,key->new HashMap<>());
        keys.put(opening.owner(),lease);
        LOG.info("APERTURE_PRIORITY armed a descending player aperture");
        return ()->{
            try{cleanup.run();}
            finally{
                keys.remove(opening.owner(),lease);
                if(keys.isEmpty())OPEN.remove(source,keys);
            }
        };
    }
    public static boolean preferPhysical(ServerPlayer player){
        if(!LAB)return false;
        var level=player.serverLevel();var keys=OPEN.get(level);
        if(keys==null)return false;
        var lease=keys.get(player.getUUID());
        if(lease==null)return false;
        if(level.getGameTime()>lease.until()){
            keys.remove(player.getUUID(),lease);
            if(keys.isEmpty())OPEN.remove(level,keys);
            return false;
        }
        return near(lease.x(),lease.y(),lease.z(),player.getX(),player.getY(),player.getZ());
    }
    // The native aperture tests the player's eye. The floor fallback tests the feet,
    // so it otherwise fires first. Limit the grace to the footprint and 3.25 blocks
    // below the aperture; an unready or failed gate must never strand a player.
    static boolean near(double cx,double plane,double cz,double x,double y,double z){
        return Math.abs(x-cx)<.5&&Math.abs(z-cz)<.5&&y>=plane-3.25&&y<=plane+5;
    }
    public static void deferred(){
        LOG.debug("APERTURE_PRIORITY gave the physical aperture first chance at floor crossing");
    }
}

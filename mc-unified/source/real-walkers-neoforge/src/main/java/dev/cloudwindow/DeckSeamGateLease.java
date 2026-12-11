package dev.cloudwindow;

import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Main-server-thread bridge. Never moves the entity, attaches it, or grants transport. */
final class DeckSeamGateLease {
    record Probe(UUID hull,long apertureEpoch,boolean overlap,boolean insideOpening,Vec3 localFeet){}
    private record Lease(DeckSeamContinuity.Stamp contact,Function<ServerPlayer,Probe> liveProbe){}
    private static final WeakHashMap<ServerPlayer,Lease> LEASES=new WeakHashMap<>();

    static void noteNativeContact(ServerPlayer rider,UUID hull,long apertureEpoch,Vec3 nativeLocalFeet,
                                  Function<ServerPlayer,Probe> liveProbe){
        LEASES.put(rider,new Lease(new DeckSeamContinuity.Stamp(
            rider.server.getTickCount(),hull,apertureEpoch,nativeLocalFeet),liveProbe));
    }
    static void discard(ServerPlayer rider){ LEASES.remove(rider); }
    static boolean veto(Entity entity){
        if(!(entity instanceof ServerPlayer rider))return false;
        var saved=LEASES.get(rider);
        if(saved==null)return false;
        long now=rider.server.getTickCount();
        if(!rider.isAlive()||rider.isSpectator()||now<saved.contact().tick()
            ||now-saved.contact().tick()>DeckSeamContinuity.MAX_TICKS){
            discard(rider);return false;
        }
        return permitsVeto(saved.contact(),now,saved.liveProbe().apply(rider));
    }
    static boolean permitsVeto(DeckSeamContinuity.Stamp s,long tick,Probe p){
        return p!=null && DeckSeamContinuity.veto(s,tick,p.hull(),p.apertureEpoch(),
            p.overlap(),p.insideOpening(),p.localFeet());
    }
    private DeckSeamGateLease(){}
}

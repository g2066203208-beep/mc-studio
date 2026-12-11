package dev.cloudwindow;

import java.lang.reflect.Method;
import java.util.function.Consumer;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

/**
 * Optional Sable 2.0.6 hook for the native aperture and broad return.
 * Do not individually migrate an attached passenger or plot-resident entity.
 * This guard alone cannot move a craft or certify destination storage.
 */
public final class SableAttachmentGuard {
    private static boolean resolved;
    private static boolean installed;
    private static Hooks hooks;
    private static boolean failureReported;
    static record Hooks(Object helper, Method containing, Method tracked) {
        static Hooks resolve(Object helper,Class<?> type)throws ReflectiveOperationException {
            return new Hooks(helper,helper.getClass().getMethod("getContaining",type),
                helper.getClass().getMethod("getTrackingOrVehicleSubLevel",type));
        }
    }

    public static boolean canTravelIndividually(Entity entity){
        if(entity.isPassenger()||entity.isVehicle()) return false;
        if(!resolved){
            installed=ModList.get().isLoaded("sable");
            if(installed) {
                try {
                    var target=Class.forName("dev.ryanhcode.sable.Sable");
                    hooks=Hooks.resolve(target.getField("HELPER").get(null),Entity.class);
                }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
                    reportOnce(failure);
                }
            }
            resolved=true;
        }
        return test(installed,hooks,entity,SableAttachmentGuard::reportOnce);
    }

    public static boolean allowCrossing(Entity entity,String route){
        boolean seamVeto=DeckSeamGateLease.veto(entity)||SableRiderSpanLab.keepTestRiderWithHull(entity)||dev.realwalkers.DeckCombatQa.owns(entity);
        if(!seamVeto&&canTravelIndividually(entity))return true;
        if(Boolean.getBoolean("nativecloud.sableGuardQa")&&entity.getTags().contains("dot_gate_sable_qa")){
            org.slf4j.LoggerFactory.getLogger("native_cloud_sable_qa").info(
                "GATE_SABLE_INDIVIDUAL_DENIED route={} dimension={} id={} tags={} seamVeto={}",
                route,entity.level().dimension().location(),entity.getUUID(),entity.getTags(),seamVeto);
        }
        return false;
    }

    static boolean test(boolean present,Hooks hooks,Object entity,Consumer<Throwable> error){
        if(!present)return true;
        if(hooks==null)return false;
        try{
            return hooks.containing().invoke(hooks.helper(),entity)==null &&
                   hooks.tracked().invoke(hooks.helper(),entity)==null;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            error.accept(failure);
            return false;
        }
    }

    private static void reportOnce(Throwable failure){
        if(failureReported)return;
        failureReported=true;
        org.slf4j.LoggerFactory.getLogger("native_cloud_window").warn(
            "Sable attachment state unavailable; refusing individual portal transfer",failure);
    }
    private SableAttachmentGuard(){}
}

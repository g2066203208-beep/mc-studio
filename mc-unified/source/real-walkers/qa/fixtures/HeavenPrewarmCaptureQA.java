package dev.realwalkers;
import angelgate.Gate;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
@EventBusSubscriber(modid="realwalkers")
public class HeavenPrewarmCaptureQA {
 static int t;static boolean active,moved,oldGravity,oldFlying;static Vec3 original;
 static ServerLevel originalLevel;static float yaw,pitch;
 static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
 @SubscribeEvent public static void tick(PlayerTickEvent.Post e){
    if(!Boolean.getBoolean("realwalkers.heaven.prewarmQA")||!(e.getEntity() instanceof ServerPlayer p)
       ||!p.server.isSingleplayer()||!p.getGameProfile().getName().equals("Dev"))return;
    if(++t==65){
        var heaven=p.server.getLevel(Gate.HEAVEN);if(heaven==null)return;
        original=p.position();originalLevel=p.serverLevel();yaw=p.getYRot();pitch=p.getXRot();
        oldGravity=p.isNoGravity();oldFlying=p.getAbilities().flying;p.getAbilities().flying=false;
        p.teleportTo(heaven,31.5,128.1,-24.5,Set.of(),0,70);
        p.setNoGravity(true);p.setDeltaMovement(Vec3.ZERO);p.onUpdateAbilities();
        active=true;LOG.info("HEAVEN_CAPTURE_QA staging at non-origin");
    }
    if(!active)return;
    if(t>65&&t<650)p.setDeltaMovement(Vec3.ZERO);
    if(t==540)LOG.info("HEAVEN_CAPTURE_QA starting camera before boundary");
    if(t==650){
        p.teleportTo(p.serverLevel(),31.5,126.6,-24.5,Set.of(),0,70);
        p.setNoGravity(false);p.setDeltaMovement(0,-1.0,0);p.hurtMarked=true;
        LOG.info("HEAVEN_CAPTURE_QA falling through boundary");
    }
    if(!moved&&t>650&&p.serverLevel().dimension().equals(Level.OVERWORLD)){
       moved=true;LOG.info("HEAVEN_CAPTURE_QA arrived {} velocity {}",p.position(),p.getDeltaMovement());
    }
    if(t==950){
       LOG.info("HEAVEN_CAPTURE_QA finalReturn={}",moved);
       p.teleportTo(originalLevel,original.x,original.y,original.z,Set.of(),yaw,pitch);
       p.setNoGravity(oldGravity);p.getAbilities().flying=oldFlying;p.onUpdateAbilities();active=false;
    }
 }
}

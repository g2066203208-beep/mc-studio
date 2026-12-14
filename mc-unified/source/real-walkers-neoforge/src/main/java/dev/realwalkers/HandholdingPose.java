package dev.realwalkers;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** This is rendered with the real character's arm and skin, not a tether, particle, or dummy. */
public final class HandholdingPose {
    private record Link(UUID other,long until) {}
    private static final Map<UUID,Link> LINKS=new HashMap<>();
    private static Object lastLevel;
    private HandholdingPose() {}
    static void receive(Handholding.Pose p) {
        var level=Minecraft.getInstance().level;
        if(level!=lastLevel){LINKS.clear();lastLevel=level;}
        if(level==null||!p.dimension().equals(level.dimension().location()))return;
        long now=System.nanoTime();
        LINKS.values().removeIf(x->x.until()<now);
        long until=now+450_000_000L;
        LINKS.put(p.leader(),new Link(p.companion(),until)); LINKS.put(p.companion(),new Link(p.leader(),until));
    }
    public static void arms(HumanoidModel<?> model, LivingEntity actor) {
        var level=Minecraft.getInstance().level;
        if(level!=lastLevel || level==null || actor.level()!=level || actor.isUsingItem()
           || actor.isCrouching()||actor.swinging||actor.isSprinting())return;
        var link=LINKS.get(actor.getUUID());
        if(link==null||link.until()<System.nanoTime())return;
        for(var entity:level.entitiesForRendering()) if(entity.getUUID().equals(link.other())) {
            Vec3 d=entity.position().subtract(actor.position());
            if(d.lengthSqr()>2.25||Math.abs(d.y)>.55)return;
            Vec3 forward=Vec3.directionFromRotation(0,actor.yBodyRot);
            Vec3 right=new Vec3(-forward.z,0,forward.x);
            double side=d.dot(right),ahead=d.dot(forward);
            if(Math.abs(side)<.34||Math.abs(ahead)>.65)return;
            var arm=side>0?model.rightArm:model.leftArm;
            arm.zRot=(float)Math.copySign(Mth.clamp((Math.abs(side)-.61)*1.45,.12,.66),side);
            arm.xRot=(float)Mth.clamp(-ahead*.74,-.40,.40);
            arm.yRot=0;
            return;
        }
    }
}

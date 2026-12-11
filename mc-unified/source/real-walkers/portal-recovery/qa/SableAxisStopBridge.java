package dev.cloudwindow;

import java.util.List;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3d;
import static dev.cloudwindow.ShipPortalSpan.*;

/** Opt-in QA adapter for a gated, upright fixture. Does not register a new hull or global collider. */
final class SableAxisStopBridge {
    static ShipPortalAxisStop.Stop intervene(ServerSubLevel craft, ServerLevel other, List<Box> bounds,
                                             Aperture aperture,double stepSeconds){
        if(other==craft.getLevel()||stepSeconds<=0||!Double.isFinite(stepSeconds))
            throw new IllegalArgumentException("distinct world and valid native step required");
        var handle=RigidBodyHandle.of(craft);
        if(!handle.isValid())throw new IllegalStateException("no live source body");
        var velocity=handle.getLinearVelocity(new Vector3d());
        var rotation=handle.getAngularVelocity(new Vector3d());
        var axis=aperture.axis();
        var v=new V(velocity.x,velocity.y,velocity.z);
        double inward=axis.value(v)*aperture.forward();
        if(inward<=0)return new ShipPortalAxisStop.Stop(PortalTerrainContacts.Health.READY,0,0);
        if(rotation.lengthSquared()>1e-6)
            throw new IllegalStateException("rotating hull not supported by the planar proof");
        var stop=ShipPortalAxisStop.find(craft.getUniqueId(),bounds,aperture,inward*stepSeconds,PortalTerrainContacts.of(other));
        double correction=ShipPortalAxisStop.correction(stop,inward,stepSeconds);
        if(correction>0){
            var dv=axis.with(new V(0,0,0),-aperture.forward()*correction);
            handle.addLinearAndAngularVelocity(new Vector3d(dv.x(),dv.y(),dv.z()),new Vector3d());
        }
        return stop;
    }
    private SableAxisStopBridge(){}
}

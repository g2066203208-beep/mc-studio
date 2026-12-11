package dev.cloudwindow;

import java.util.UUID;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import static dev.cloudwindow.ShipPortalSpan.V;

/** Pose and motion for one actor tracked by the hull on both sides. No entity teleport or collision side effects. */
final class ShipRiderMotion {
    enum Mode { DECK_CONTACT, AIRBORNE_NEAR_DECK, SEATED }
    record Frame(V worldPivot,Quaterniondc rotation,V linear,V angular) {
        Frame{
            if(worldPivot==null||rotation==null||linear==null||angular==null||
                !Double.isFinite(rotation.lengthSquared())||Math.abs(rotation.lengthSquared()-1)>.003)
                throw new IllegalArgumentException("invalid body frame");
            rotation=new Quaterniond(rotation).normalize();
        }
        @Override public Quaterniondc rotation(){return new Quaterniond(rotation);}
    }
    record Rider(UUID rider,UUID vessel,V position,V velocity,V facing,Mode mode,boolean crouching,boolean sprinting,String seat) {
        Rider{
            if(rider==null||vessel==null||position==null||velocity==null||facing==null||mode==null||
                mode==Mode.SEATED&&(seat==null||seat.isBlank()))
                throw new IllegalArgumentException("unidentified rider or seat");
        }
    }
    record Attachment(UUID rider,UUID vessel,V offset,V relativeVelocity,V relativeFacing,Mode mode,boolean crouching,boolean sprinting,String seat) {}
    static Attachment capture(Rider actor,Frame ship){
        V arm=actor.position.minus(ship.worldPivot);
        V bodyVelocity=ship.linear.plus(ship.angular.cross(arm));
        return new Attachment(actor.rider,actor.vessel,rotateInverse(ship,arm),
            rotateInverse(ship,actor.velocity.minus(bodyVelocity)),rotateInverse(ship,actor.facing),
            actor.mode,actor.crouching,actor.sprinting,actor.seat);
    }
    static Rider restore(Attachment saved,UUID hull,Frame ship){
        if(!hull.equals(saved.vessel))throw new IllegalArgumentException("attachment belongs to another hull");
        V arm=rotate(ship,saved.offset);
        V bodyVelocity=ship.linear.plus(ship.angular.cross(arm));
        return new Rider(saved.rider,hull,ship.worldPivot.plus(arm),
            bodyVelocity.plus(rotate(ship,saved.relativeVelocity)),rotate(ship,saved.relativeFacing),
            saved.mode,saved.crouching,saved.sprinting,saved.seat);
    }
    private static V rotate(Frame f,V v){
        var r=f.rotation.transform(new Vector3d(v.x(),v.y(),v.z()));return new V(r.x,r.y,r.z);
    }
    private static V rotateInverse(Frame f,V v){
        var r=new Quaterniond(f.rotation).conjugate().transform(new Vector3d(v.x(),v.y(),v.z()));return new V(r.x,r.y,r.z);
    }
    private ShipRiderMotion(){}
}

package dev.cloudwindow;

import java.util.UUID;
import org.joml.Quaterniond;
import static dev.cloudwindow.ShipRiderMotion.*;
import static dev.cloudwindow.ShipPortalSpan.V;

public final class ShipRiderMotionCheck {
    static void ok(boolean v){if(!v)throw new AssertionError();}
    static void near(V a,V b){ok(Math.abs(a.x()-b.x())<1e-7&&Math.abs(a.y()-b.y())<1e-7&&Math.abs(a.z()-b.z())<1e-7);}
    public static void main(String... args){
        var id=UUID.randomUUID();var player=UUID.randomUUID();
        var q=new Quaterniond().rotationXYZ(.12,.61,.19);
        var drift=new V(4,.1,-2);var spin=new V(.7,.01,.12);
        var before=new Frame(new V(2,125,3),q,drift,spin);
        V translation=new V(0,192,0);var after=new Frame(before.worldPivot().plus(translation),q,drift,spin);
        for(var m:Mode.values()){
            var actor=new Rider(player,id,new V(4,126,1.5),new V(3,.68,-.12),new V(.3,.5,.1),m,m==Mode.DECK_CONTACT,true,
                m==Mode.SEATED?"pilot-0":null);
            var saved=capture(actor,before);
            var came=restore(saved,id,after);
            near(came.position(),actor.position().plus(translation));
            near(came.velocity(),actor.velocity());near(came.facing(),actor.facing());
            ok(came.mode()==m&&came.crouching()==actor.crouching()&&came.sprinting()&&java.util.Objects.equals(came.seat(),actor.seat()));
            try{restore(saved,UUID.randomUUID(),after);throw new AssertionError();}catch(IllegalArgumentException expected){}
        }
        var standing=new Rider(player,id,new V(4,125,3),drift.plus(spin.cross(new V(2,0,0))),new V(1,0,0),Mode.DECK_CONTACT,false,false,null);
        near(capture(standing,before).relativeVelocity(),new V(0,0,0));
        System.out.println("ShipRiderMotionCheck: standing, crouch/sprint, airborne and seat offset, facing and velocity preserved on moving/rotating hull.");
    }
}

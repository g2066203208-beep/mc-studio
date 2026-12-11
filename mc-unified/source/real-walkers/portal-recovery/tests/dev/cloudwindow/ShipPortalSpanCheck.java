package dev.cloudwindow;
import static dev.cloudwindow.ShipPortalSpan.*;
import java.util.List;
import java.util.UUID;
public final class ShipPortalSpanCheck {
    static void ok(boolean valid){if(!valid)throw new AssertionError();}
    static Box hull(Axis axis,double min,double max){return new Box(axis.with(new V(-1,-1,-1),min),axis.with(new V(2,2,2),max));}
    public static void main(String[] args){
        var id=UUID.randomUUID();
        for(var axis:Axis.values())for(int dir:new int[]{1,-1}){
            var gate=new Aperture(axis,0,dir,new V(100,200,-30));
            var far=dir>0?hull(axis,1,3):hull(axis,-3,-1);
            var near=dir>0?hull(axis,-3,-1):hull(axis,1,3);
            var straddle=hull(axis,-2,3);
            var one=split(id,List.of(straddle),gate);
            ok(one.straddles()&&!one.mayHandOff());
            var a=one.source().getFirst();var b=one.target().getFirst();
            ok(a.owner().equals(id)&&b.owner().equals(id)&&a.hullPart()==b.hullPart());
            ok(Math.abs(a.bounds().volume()+b.bounds().volume()-straddle.volume())<1e-8);
            ok(split(id,List.of(far),gate).mayHandOff());
            ok(!split(id,List.of(far,near),gate).mayHandOff());
            var center=new V(0,0,0);var hit=axis.with(new V(1,2,3),dir*.75);var impulse=new V(2,3,5);
            var mapped=mappedContact(Side.TARGET,hit.plus(gate.targetOffset()),impulse,center,gate);
            ok(mapped.force().equals(impulse));
            var expected=hit.cross(impulse);
            ok(Math.abs(mapped.moment().x()-expected.x())<1e-8&&Math.abs(mapped.moment().y()-expected.y())<1e-8&&Math.abs(mapped.moment().z()-expected.z())<1e-8);
            var seam=axis.with(new V(1,2,3),0);
            ok(mappedContact(Side.SOURCE,seam,impulse,center,gate)!=null);
            ok(mappedContact(Side.TARGET,seam.plus(gate.targetOffset()),impulse,center,gate)==null);
        }
        System.out.println("ShipPortalSpanCheck: shared identity spans 6 directions; piece volumes conserved; mapped contacts; handoff only after the tail clears.");
    }
}

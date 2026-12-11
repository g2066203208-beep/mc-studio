package dev.cloudwindow;
import java.util.List;
import java.util.UUID;
public final class OccupiedRoundTripProtocolCheck {
    public static void main(String[] args){
        var id=UUID.randomUUID();
        var down=new ShipPortalSpan.Aperture(ShipPortalSpan.Axis.Y,127.125,-1,new ShipPortalSpan.V(0,-7,0));
        var up=ShipPortalSpan.reverse(down);
        require(up.sourcePlane()==120.125&&up.targetPlane()==127.125&&up.forward()==1,"reverse plane");
        require(ShipPortalSpan.reverse(up).equals(down),"inverse twice");
        var hull=new ShipPortalSpan.Box(new ShipPortalSpan.V(-2,124,-2),new ShipPortalSpan.V(2,126,2));
        var lower=ShipPortalSpan.split(id,List.of(hull),down);
        require(lower.mayHandOff(),"down tail clearance");
        var relocated=lower.target().getFirst().bounds();
        require(ShipPortalSpan.split(id,List.of(relocated),up).target().isEmpty(),"returned hull starts on source side");
        var crossing=relocated.shifted(new ShipPortalSpan.V(0,3,0));
        require(ShipPortalSpan.split(id,List.of(crossing),up).straddles(),"up straddle");
        require(ShipPortalSpan.split(id,List.of(crossing.shifted(new ShipPortalSpan.V(0,2,0))),up).mayHandOff(),"up tail clearance");
        require(HeavenReturnWindow.isPairedRoute(true,false,false,true)&&HeavenReturnWindow.isPairedRoute(false,true,true,false),"both routes");
        require(!HeavenReturnWindow.isPairedRoute(true,false,true,false)&&!HeavenReturnWindow.isPairedRoute(false,true,false,true),"reject same worlds");
        for(int width:new int[]{2,4,6,10})for(int y:new int[]{-64,63,127,319}){
            int wire=HeavenReturnWindow.encodeHeight(y,width);
            require(HeavenReturnWindow.decodeWidth(wire)==width&&HeavenReturnWindow.decodeHeight(wire,width)==y,"width and height roundtrip");
        }
        require(ScenicFlightProfile.clearance(120,1,90,92)==28,"down clearance uses top of hull");
        require(ScenicFlightProfile.clearance(127,-1,155,161)==28,"up clearance uses bottom of hull");
        var profile=new ScenicFlightProfile();
        profile.afterCrossing(1,-1.8);
        double prev=-1.8;
        for(int i=0;i<80;i++){
            double v=profile.tick(1,5,-1.8,true);
            require(Math.abs(v-prev)<=ScenicFlightProfile.MAX_STEP+1e-9&&v<=0,"gentle departure without early reverse");
            prev=v;
        }
        for(int i=0;i<ScenicFlightProfile.HOLD_TICKS-1;i++){
            profile.tick(1,28,0,true);
            require(profile.phase()!=ScenicFlightProfile.Phase.APPROACH,"hold duration");
        }
        profile.tick(1,28,0,false);
        require(profile.phase()==ScenicFlightProfile.Phase.HOLD,"wait for acknowledged target");
        profile.tick(1,28,0,true);
        require(profile.phase()==ScenicFlightProfile.Phase.APPROACH,"return after clearance and hold");
        require(Math.abs(ScenicFlightProfile.gravityCompensated(0)-.789566)<.03,"real hover gravity bias");
        for(int direction:new int[]{1,-1}){
            var flight=new ScenicFlightProfile();flight.afterCrossing(direction,-direction*1.8);
            double clearance=5,velocity=-direction*1.8;
            boolean returned=false;
            for(int tick=0;tick<3600;tick++){
                double request=flight.tick(direction,clearance,velocity,true);
                // Simplified measured stationary-bias response, not a Sable physics simulation.
                velocity+=(ScenicFlightProfile.gravityCompensated(request)-.789566-velocity)*.35;
                clearance-=direction*velocity/20;
                if(flight.phase()==ScenicFlightProfile.Phase.APPROACH){require(Math.abs(clearance-28)<=1.5,"settled before reversing");returned=true;break;}
            }
            require(returned,"both directions leave hover with measured gravity bias");
        }
        System.out.println("OCCUPIED_ROUND_TRIP_PROTOCOL PASS (geometry and encoding only; not Minecraft flight)");
    }
    static void require(boolean v,String why){if(!v)throw new AssertionError(why);}
}

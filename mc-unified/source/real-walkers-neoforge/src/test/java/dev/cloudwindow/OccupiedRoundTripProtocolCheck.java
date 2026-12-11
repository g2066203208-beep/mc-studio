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
        System.out.println("OCCUPIED_ROUND_TRIP_PROTOCOL PASS (geometry and encoding only; not Minecraft flight)");
    }
    static void require(boolean v,String why){if(!v)throw new AssertionError(why);}
}

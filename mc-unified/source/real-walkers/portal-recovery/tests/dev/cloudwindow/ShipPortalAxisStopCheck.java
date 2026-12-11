package dev.cloudwindow;

import java.util.List;
import java.util.UUID;
import static dev.cloudwindow.ShipPortalSpan.*;

public final class ShipPortalAxisStopCheck {
    public static void main(String[] args){
        for(var a:Axis.values())for(int sign:new int[]{1,-1}){
            var aperture=new Aperture(a,0,sign,a.with(new V(0,0,0),103));
            var from=new Box(a.with(new V(0,0,0), sign>0?-1:.1),a.with(new V(1,1,1),sign>0?-.1:1));
            var collision=new Box(a.with(new V(0,0,0),sign>0?103.2:102.5),a.with(new V(1,1,1),sign>0?103.5:102.8));
            var side=new Box(a.with(new V(3,3,3),axisLow(a,collision)),a.with(new V(4,4,4),axisHigh(a,collision)));
            var blocked=ShipPortalAxisStop.find(UUID.randomUUID(),List.of(from),aperture,.5,terrain(true,collision,side));
            near(.3,blocked.allowedTravel());
            if(blocked.projectedContacts()!=1||!blocked.ready())throw new AssertionError("incorrect target contact");
            near(4,ShipPortalAxisStop.correction(blocked,10,.05));
            var clear=ShipPortalAxisStop.find(UUID.randomUUID(),List.of(from),aperture,.5,terrain(true,side));
            near(.5,clear.allowedTravel());
            var absent=ShipPortalAxisStop.find(UUID.randomUUID(),List.of(from),aperture,.5,terrain(false,side));
            if(absent.ready()||absent.allowedTravel()!=0)throw new AssertionError("unloaded target path must not permit motion");
            var before=ShipPortalAxisStop.find(UUID.randomUUID(),List.of(from),aperture,.05,terrain(false,side));
            if(!before.ready())throw new AssertionError("no remote work before reaching the seam");
        }
        System.out.println("ShipPortalAxisStopCheck: six axis directions, destination-only swept obstacle, no work before seam, unloaded fail closed.");
    }
    static double axisLow(Axis a,Box b){return a.value(b.min());}
    static double axisHigh(Axis a,Box b){return a.value(b.max());}
    static PortalTerrainContacts.Terrain terrain(boolean present, Box... b){
        return new PortalTerrainContacts.Terrain(){
            public boolean loaded(int x,int z){return present;}
            public Iterable<Box> shapes(Box ignored){return List.of(b);}
        };
    }
    static void near(double want,double actual){if(Math.abs(want-actual)>1e-8)throw new AssertionError(want+" != "+actual);}
}

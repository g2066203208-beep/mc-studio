package dev.cloudwindow;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static dev.cloudwindow.ShipPortalSpan.*;

/** Bounded, translation-only static terrain sweep used for opt-in seam QA.
 * The caller still owns Sable stepping, off-axis/rotational collision, and local terrain.
 */
final class ShipPortalAxisStop {
    record Stop(PortalTerrainContacts.Health health,double allowedTravel,int projectedContacts){
        boolean ready(){return health==PortalTerrainContacts.Health.READY;}
    }
    static Stop find(UUID id,List<Box> inSourceSpace,Aperture gate,double travel,
                     PortalTerrainContacts.Terrain remote){
        if(!Double.isFinite(travel)||travel<0||travel>1)throw new IllegalArgumentException("invalid sweep travel");
        if(travel==0)return new Stop(PortalTerrainContacts.Health.READY,0,0);
        var axis=gate.axis();
        var move=axis.with(new V(0,0,0),travel*gate.forward());
        var swept=new ArrayList<Box>(inSourceSpace.size());
        for(var b:inSourceSpace){
            var m=b.shifted(move);
            double lo=Math.min(axis.value(b.min()),axis.value(m.min()));
            double hi=Math.max(axis.value(b.max()),axis.value(m.max()));
            swept.add(new Box(axis.with(b.min(),lo),axis.with(b.max(),hi)));
        }
        var span=split(id,swept,gate);
        if(span.target().isEmpty())return new Stop(PortalTerrainContacts.Health.READY,travel,0);
        // Do not duplicate ordinary local terrain contacts: Sable already resolves those.
        var farOnly=new Span(id,List.of(),span.target());
        var fetched=PortalTerrainContacts.query(farOnly,remote,remote);
        if(fetched.health()!=PortalTerrainContacts.Health.READY)
            return new Stop(fetched.health(),0,0);
        double link=axis.value(gate.targetOffset());
        double allowed=travel;
        for(var c:fetched.overlaps()){
            var original=inSourceSpace.get(c.ship().hullPart());
            double leading=gate.forward()==1?axis.value(original.max()):axis.value(original.min());
            double first=gate.forward()==1?axis.value(c.terrain().min()):axis.value(c.terrain().max());
            first-=link;
            double gap=(first-leading)*gate.forward();
            allowed=Math.min(allowed,Math.max(0,gap));
        }
        return new Stop(fetched.health(),allowed,fetched.overlaps().size());
    }
    /** Outward delta-v to cap inward travel without changing lateral/angular motion. */
    static double correction(Stop stop,double inwardSpeed,double seconds){
        if(!Double.isFinite(seconds)||seconds<=0||!Double.isFinite(inwardSpeed))
            throw new IllegalArgumentException("invalid step");
        return Math.max(0,inwardSpeed-(stop.ready()?stop.allowedTravel()/seconds:0));
    }
    private ShipPortalAxisStop(){}
}

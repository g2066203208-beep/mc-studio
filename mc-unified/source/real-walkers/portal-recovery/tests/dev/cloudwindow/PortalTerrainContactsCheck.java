package dev.cloudwindow;
import static dev.cloudwindow.ShipPortalSpan.*;
import static dev.cloudwindow.PortalTerrainContacts.*;
import java.util.List;
import java.util.UUID;
public final class PortalTerrainContactsCheck {
    private static Box box(double x0,double x1){return new Box(new V(x0,0,0),new V(x1,1,1));}
    private static Terrain terrain(boolean loaded,Box... boxes){return new Terrain(){
        public boolean loaded(int x,int z){return loaded;}
        public Iterable<Box> shapes(Box b){return List.of(boxes);}
    };}
    private static void ok(boolean test){if(!test)throw new AssertionError();}
    public static void main(String... args){
        var gate=new Aperture(Axis.X,0,1,new V(100,0,0));
        var ship=split(UUID.randomUUID(),List.of(box(-2,2)),gate);
        var result=query(ship,terrain(true,box(-1,0),box(0,1)),terrain(true,box(100,101)));
        ok(result.health()==Health.READY&&result.overlaps().size()==2);
        ok(result.overlaps().get(0).ship().side()==Side.SOURCE);
        ok(result.overlaps().get(1).ship().side()==Side.TARGET);
        ok(result.overlaps().get(0).ship().owner().equals(result.overlaps().get(1).ship().owner()));
        ok(query(ship,terrain(true,box(-1,0)),terrain(false)).health()==Health.MISSING_CHUNK);
        var huge=split(UUID.randomUUID(),List.of(new Box(new V(-80,0,0),new V(80,40,40))),gate);
        ok(query(huge,terrain(true),terrain(true)).health()==Health.LIMIT_EXCEEDED);
        System.out.println("PortalTerrainContactsCheck: both clipped halves query their own terrain; unloaded/capped is not clear.");
    }
}

package dev.cloudwindow;

public final class ShipPortalFortyBlockCheck {
    private static final ShipPortalFit.OpenCell OPEN=(x,z)->x>=-20&&x<20&&z>=-20&&z<20;
    private static ShipPortalFit.Result check(double w,double drift,ShipPortalFit.OpenCell destination){
        var first=new ShipPortalFit.Hull(-w/2,101,-w/2,w/2,104,w/2);
        var next=new ShipPortalFit.Hull(-w/2+drift,99,-w/2,w/2+drift,102,w/2);
        return ShipPortalFit.crossing(first,next,100,false,.125,OPEN,destination,0,0);
    }
    public static void main(String[] args){
        must(check(24,0,OPEN)==ShipPortalFit.Result.READY,"24-wide centered vessel");
        must(check(38,0,OPEN)==ShipPortalFit.Result.READY,"38-wide centered vessel");
        must(check(38,2,OPEN)==ShipPortalFit.Result.BLOCKED,"swept side clearance");
        must(check(41,0,OPEN)==ShipPortalFit.Result.BLOCKED,"reject oversized envelope");
        must(check(24,0,(x,z)->OPEN.isOpen(x,z)&&(x!=0||z!=0))==ShipPortalFit.Result.BLOCKED,"exit cell obstruction");
        System.out.println("40x40 envelope: centered fit, sweep, size, and destination obstruction assertions passed.");
    }
    private static void must(boolean value,String message){if(!value)throw new AssertionError(message);}
}

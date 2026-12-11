package dev.cloudwindow;

/** Side-effect-free check for horizontal gate openings using the entire moving Sable hull envelope. */
final class ShipPortalFit {
    @FunctionalInterface interface OpenCell { boolean isOpen(int x,int z); }
    enum Result { NOT_APPROACHING, BLOCKED, READY }
    record Hull(double minX,double minY,double minZ,double maxX,double maxY,double maxZ) {
        Hull{
            for(double v:new double[]{minX,minY,minZ,maxX,maxY,maxZ})
                if(!Double.isFinite(v)||Math.abs(v)>30_000_064)throw new IllegalArgumentException("invalid hull");
            if(minX>=maxX||minY>=maxY||minZ>=maxZ)throw new IllegalArgumentException("empty hull");
        }
    }
    static Result crossing(Hull before,Hull now,double y,boolean up,double clearance,
                           OpenCell sourceHole,OpenCell destinationHole,int destX,int destZ){
        if(!Double.isFinite(y)||!Double.isFinite(clearance)||clearance<0||clearance>=1)throw new IllegalArgumentException();
        double a=up?before.maxY():before.minY(),b=up?now.maxY():now.minY();
        if(up?!(a<y&&b>=y):!(a>y&&b<=y))return Result.NOT_APPROACHING;
        int x0=(int)Math.floor(Math.min(before.minX(),now.minX())-clearance);
        int x1=(int)Math.floor(Math.nextDown(Math.max(before.maxX(),now.maxX())+clearance));
        int z0=(int)Math.floor(Math.min(before.minZ(),now.minZ())-clearance);
        int z1=(int)Math.floor(Math.nextDown(Math.max(before.maxZ(),now.maxZ())+clearance));
        if((long)(x1-x0+1)*(z1-z0+1)>4096)return Result.BLOCKED;
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++)
            if(!sourceHole.isOpen(x,z)||!destinationHole.isOpen(Math.addExact(destX,x),Math.addExact(destZ,z)))
                return Result.BLOCKED;
        return Result.READY;
    }
    private ShipPortalFit(){}
}

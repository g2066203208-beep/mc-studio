package dev.cloudwindow;

/** Integer-anchored one-to-one block grid for adjoining distinct worlds. No coordinate scaling. */
public record AxisSeamGrid(GridAnchor a,GridAnchor b,boolean positiveFromA,double hysteresis) {
    public AxisSeamGrid {
        if(a==null||b==null||!Double.isFinite(hysteresis)||hysteresis<0||hysteresis>=0.5)
            throw new IllegalArgumentException("Invalid seam anchors or hysteresis");
    }
    public record GridAnchor(int x,int y,int z){}
    public record Point(double x,double y,double z){}

    public Point map(boolean fromA,Point p){
        var from=fromA?a:b;
        var to=fromA?b:a;
        return new Point(p.x+((double)to.x-from.x),p.y+((double)to.y-from.y),p.z+((double)to.z-from.z));
    }

    /** The boundary block column belongs to the east side; no invisible neighbor edits. */
    public boolean ownsBlock(boolean sideA,int blockX){
        int plane=(sideA?a:b).x;
        boolean ownsWest=sideA==positiveFromA;
        return ownsWest?blockX<plane:blockX>=plane;
    }

    public boolean crossed(boolean fromA,double beforeX,double afterX){
        boolean east=fromA==positiveFromA;
        int plane=(fromA?a:b).x;
        return east?beforeX<=plane+hysteresis&&afterX>plane+hysteresis:
            beforeX>=plane-hysteresis&&afterX<plane-hysteresis;
    }
}

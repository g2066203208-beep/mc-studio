package dev.cloudwindow;

/** Shared, bounded destination-interest footprint. Does not own world data or physics. */
final class PortalInterestWindow {
    record Column(int x,int z,int ticketRadius) {}
    private PortalInterestWindow(){}
    static java.util.List<Column> centered(int cx,int cz,int width){
        if(width<2||width>12||(width&1)!=0)throw new IllegalArgumentException("invalid portal footprint");
        var result=new java.util.ArrayList<Column>(width*width);
        for(int dz=-width/2;dz<width/2;dz++)for(int dx=-width/2;dx<width/2;dx++){
            boolean near=dx>=-1&&dx<=0&&dz>=-1&&dz<=0;
            result.add(new Column(cx+dx,cz+dz,near?2:0));
        }
        result.sort(java.util.Comparator.comparingInt(p->
            Math.max(Math.abs(2*(p.x()-cx)+1),Math.abs(2*(p.z()-cz)+1))));
        return java.util.List.copyOf(result);
    }
}

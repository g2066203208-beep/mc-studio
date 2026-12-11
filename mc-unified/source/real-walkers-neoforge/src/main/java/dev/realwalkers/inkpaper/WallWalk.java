package dev.realwalkers.inkpaper;

/** A paper-form surface path, not a volume noclip rule. No unavailable block is traversable. */
final class WallWalk {
    record Cell(int x,int y,int z){
        Cell add(Face f){return new Cell(x+f.x,y+f.y,z+f.z);}
        Cell up(){return new Cell(x,y+1,z);}
    }
    enum Face {
        NORTH(0,0,-1), EAST(1,0,0), SOUTH(0,0,1), WEST(-1,0,0), UP(0,1,0), DOWN(0,-1,0);
        final int x,y,z;
        Face(int x,int y,int z){this.x=x;this.y=y;this.z=z;}
        Face opposite(){return switch(this){case UP->DOWN;case DOWN->UP;default->tangent(1).tangent(1);};}
        Face tangent(int sign){if(y!=0)throw new IllegalArgumentException();return values()[(ordinal()+(sign>0?1:3))&3];}
    }
    enum Change { STRAIGHT, OUTER_CORNER, BLOCKED, DETACHED }
    interface World {
        boolean loaded(Cell p);
        boolean supports(Cell p,Face direction);
        boolean air(Cell p);
    }
    record Anchor(Cell wall,Face normal){}
    record Step(Change change, Anchor anchor){}
    record Pose(double x,double z,double nx,double nz){}

    static Step advance(World world,Anchor a,int sideways){
        if(sideways!=1&&sideways!=-1)throw new IllegalArgumentException("left or right required");
        if(!holds(world,a.wall,a.normal)||!empty(world,a.wall.add(a.normal)))return new Step(Change.DETACHED,a);
        var tangent=a.normal.tangent(sideways);
        var next=a.wall.add(tangent);
        var diagonal=next.add(a.normal);
        if(!empty(world,diagonal))return new Step(Change.BLOCKED,a);
        if(holds(world,next,a.normal))return new Step(Change.STRAIGHT,new Anchor(next,a.normal));
        if(empty(world,next)&&holds(world,a.wall,tangent))
            return new Step(Change.OUTER_CORNER,new Anchor(a.wall,tangent));
        return new Step(Change.BLOCKED,a);
    }
    static Step vertical(World world,Anchor a,int direction){
        if(direction!=1&&direction!=-1)throw new IllegalArgumentException("up or down required");
        if(!holds(world,a.wall,a.normal)||!empty(world,a.wall.add(a.normal)))return new Step(Change.DETACHED,a);
        var under=new Cell(a.wall.x,a.wall.y+direction,a.wall.z);
        if(holds(world,under,a.normal)&&empty(world,under.add(a.normal)))
            return new Step(Change.STRAIGHT,new Anchor(under,a.normal));
        return new Step(Change.BLOCKED,a);
    }
    private static boolean holds(World world,Cell w,Face f){
        return world.loaded(w)&&world.loaded(w.up())&&world.supports(w,f)&&world.supports(w.up(),f);
    }
    private static boolean empty(World world,Cell w){
        return world.loaded(w)&&world.loaded(w.up())&&world.air(w)&&world.air(w.up());
    }
    /** The fold keeps the original wall heading; the two-cell sheet lands inward. */
    record Fold(Cell edge,Face wall,Face floor){}
    record FoldPose(double x,double y,double z,double nx,double ny,double nz,double ux,double uy,double uz){}
    static Fold fold(World world,Anchor a,int direction){
        if((direction!=1&&direction!=-1)||a.normal.y!=0)throw new IllegalArgumentException();
        if(!holds(world,a.wall,a.normal)||!empty(world,a.wall.add(a.normal)))return null;
        var f=direction>0?Face.UP:Face.DOWN;
        var rim=direction>0?a.wall.up():a.wall;
        var landing=rim.add(a.normal.opposite());
        if(!world.loaded(rim)||!world.loaded(landing)||!world.supports(rim,f)||!world.supports(landing,f))return null;
        if(!airCell(world,rim.add(f))||!airCell(world,landing.add(f))||!airCell(world,rim.add(f).add(a.normal)))return null;
        return new Fold(rim,a.normal,f);
    }
    static boolean supportsFold(World world,Fold p){
        var next=p.edge.add(p.wall.opposite());
        return world.loaded(p.edge)&&world.loaded(next)&&world.supports(p.edge,p.floor)&&world.supports(next,p.floor)
            &&airCell(world,p.edge.add(p.floor))&&airCell(world,next.add(p.floor));
    }
    static Face horizontalSide(World world,Fold f,int direction){
        if(direction!=1&&direction!=-1)throw new IllegalArgumentException();
        if(!supportsFold(world,f))return null;
        var side=f.wall.tangent(direction);
        var inner=f.edge.add(f.wall.opposite());
        for(var row:new Cell[]{f.edge,inner}){
            var neighbor=row.add(side);
            if(!world.supports(row,side)||!airCell(world,neighbor)||!airCell(world,neighbor.add(f.floor)))return null;
        }
        return side;
    }
    private static boolean airCell(World world,Cell p){return world.loaded(p)&&world.air(p);}
    static FoldPose foldPose(Fold p,double progress,double gap){
        if(!Double.isFinite(progress)||!(gap>0))throw new IllegalArgumentException();
        double q=Math.max(0,Math.min(1,progress));
        double t=q*q*(3-2*q)*Math.PI*.5,c=Math.cos(t),s=Math.sin(t),d=p.floor.y;
        var a=p.wall;var b=p.edge;
        double nx=a.x*c,ny=d*s,nz=a.z*c;
        double ux=-d*a.x*s,uy=c,uz=-d*a.z*s;
        // Use a point in the outside quadrant during the turn. Never rotate a
        // standing two-block sprite through the rim: slide its center to the edge,
        // then rotate while clear, then slide one block inward along the new face.
        double shift=Math.cos(2*t);
        double e=Math.min(1,2*s*c);
        return new FoldPose(b.x+.5+.5*a.x+nx*(gap+e)-d*ux*shift,
            b.y+.5+.5*d+ny*(gap+e)-d*uy*shift,
            b.z+.5+.5*a.z+nz*(gap+e)-d*uz*shift, nx,ny,nz,ux,uy,uz);
    }
    static Pose outerPose(Anchor from,Anchor to,double progress,double clearance){
        Face a=from.normal,b=to.normal;
        if(!from.wall.equals(to.wall)||a.x*b.x+a.z*b.z!=0||!Double.isFinite(progress)||!(clearance>0))throw new IllegalArgumentException();
        var w=from.wall;
        double q=Math.min(1,Math.max(0,progress));
        double t=q*q*(3-2*q)*Math.PI*.5;
        double nx=a.x*Math.cos(t)+b.x*Math.sin(t),nz=a.z*Math.cos(t)+b.z*Math.sin(t);
        double x0=w.x+.5+.5*(a.x+b.x),z0=w.z+.5+.5*(a.z+b.z);
        return new Pose(x0+nx*clearance,z0+nz*clearance,nx,nz);
    }
    private WallWalk(){}
}

package dev.realwalkers.worldgen;

import java.util.List;
import java.util.Optional;
import dev.realwalkers.worldgen.NationLayoutPlanner.Cell;
import dev.realwalkers.worldgen.RoadFootpath.*;
public final class RoadFootpathCheck {
    private static final List<Cell> CORRIDOR=List.of(new Cell(-1,0),new Cell(0,0),new Cell(1,0));
    private static final Point START=new Point(-7,80,8), END=new Point(21,81,8);
    private static Optional<Surface> safe(int y){return Optional.of(new Surface(y,true,true,true,true));}
    public static void main(String[] args){
        // An obstacle occupies the apparent straight line; a one-block step and dry detour exist.
        var road=RoadFootpath.refine(CORRIDOR,START,END,(x,z)->
            x==0&&z!=10?Optional.empty():safe(x<10?80:81)).orElseThrow();
        if(!road.getFirst().equals(START)||!road.getLast().equals(END)||
            road.stream().filter(p->p.x()==0).anyMatch(p->p.z()!=10))throw new AssertionError(road);
        for(int i=1;i<road.size();i++){
            var a=road.get(i-1);var b=road.get(i);
            if(Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z())!=1||Math.abs(a.y()-b.y())>1)
                throw new AssertionError("not walkable "+a+" -> "+b);
        }
        for(Terrain terrain:List.<Terrain>of(
             (x,z)->x==0?Optional.empty():safe(x<10?80:81),
             (x,z)->Optional.of(new Surface(x<10?80:81,true,x!=0,true,true)),
             (x,z)->Optional.of(new Surface(x<10?80:81,true,true,x!=0,true)),
             (x,z)->Optional.of(new Surface(x<10?80:81,x!=0,true,true,true)),
             (x,z)->safe(x==0?85:(x<10?80:81)),
             (x,z)->Optional.of(new Surface(x<10?80:81,true,true,true,x!=9)))){
            if(RoadFootpath.refine(CORRIDOR,START,END,terrain).isPresent())
                throw new AssertionError("path crossed unknown ground, water, low ceiling, no support, or cliff");
        }
        if(RoadFootpath.refine(List.of(new Cell(-1,0),new Cell(1,0)),START,END,(x,z)->safe(80)).isPresent()||
           RoadFootpath.refine(CORRIDOR,new Point(-7,82,8),END,(x,z)->safe(x<10?80:81)).isPresent())
           throw new AssertionError("accepted invalid route or unverified endpoint");
        var repeat=RoadFootpath.refine(CORRIDOR,START,END,(x,z)->
            x==0&&z!=10?Optional.empty():safe(x<10?80:81)).orElseThrow();
        if(!road.equals(repeat))throw new AssertionError("nondeterministic route");
        System.out.println("RoadFootpathCheck: real block-scale detour, cardinal steps and rejection of six unsafe crossings; deterministic result.");
    }
}

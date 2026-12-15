package dev.realwalkers.city;

import java.util.*;
import static dev.realwalkers.city.RoadSurfacePlanner.Point;
public class MapRoadEditorGeometryTest {
    private static Point at(int x,int z){return new Point(x,z);}
    private static void require(boolean q,String why){if(!q)throw new AssertionError(why);}
    private static void refuses(List<Point> q){
        try{MapRoadEditorPlan.line(q);throw new AssertionError("accepted an invalid path");}
        catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args){
        var points=List.of(at(-35,-6),at(-20,-6),at(-20,9),at(16,23));
        var line=MapRoadEditorPlan.line(points);
        require(line.getFirst().equals(points.getFirst())&&line.getLast().equals(points.getLast()),"endpoints");
        require(line.containsAll(points),"every waypoint preserved");
        for(int i=1;i<line.size();i++){
            Point a=line.get(i-1),b=line.get(i);require(Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z())==1,"connected cardinal steps");
        }
        var shapes=MapRoadEditorPlan.footprint(points,-61);
        var map=new HashMap<Point,TradePavingPlan.Paver>();
        for(var p:shapes){require(map.put(p.point(),p)==null,"one write per position");require(p.y()==-61,"flat height");}
        require(map.keySet().containsAll(line),"the paving covers every center block");
        for(int z=-8;z<=-4;z++)require(map.containsKey(at(-32,z)),"width is five");
        require(!map.containsKey(at(-32,-9))&&!map.containsKey(at(-32,-3)),"straight width not enlarged");
        require(map.get(at(-32,-8)).shoulder()&&!map.get(at(-32,-6)).shoulder(),"keeps original shoulder semantics");
        for(int x=-22;x<=-18;x++)for(int z=-8;z<=-4;z++)require(map.containsKey(at(x,z)),"corner has no holes");
        var modules=TradePavingPlan.modules(shapes);require(modules.size()>=6,"partitioned across chunks, including negative coordinates");
        for(var module:modules)for(var block:module.pieces()){
            require((block.point().x()>>4)==module.chunk().x()&&(block.point().z()>>4)==module.chunk().z(),"write exactly grouped by native chunk coordinate");
        }
        refuses(List.of());refuses(List.of(at(0,0),at(0,0)));refuses(List.of(at(0,0),at(513,0)));
        refuses(List.of(at(0,0),at(10,0),at(0,0)));
        refuses(List.of(at(Integer.MAX_VALUE,0),at(0,0)));
        System.out.println("PASS native template contract: "+line.size()+" center blocks, "+shapes.size()+" pavers, "+modules.size()+" modules, no gaps or duplicate writes, stable exact waypoints.");
    }
}

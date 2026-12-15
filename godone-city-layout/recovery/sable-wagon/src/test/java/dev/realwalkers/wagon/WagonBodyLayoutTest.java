package dev.realwalkers.wagon;
import java.util.*;
import static dev.realwalkers.wagon.WagonBodyLayout.*;
public final class WagonBodyLayoutTest {
    static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    public static void main(String[] args) {
        var p=WagonBodyLayout.plan(true);var body=WagonBodyLayout.plan(false);
        ok(p.frame().size()==32,"32 real chassis blocks");
        ok(p.frame().equals(body.frame())&&p.axles().size()==4&&body.axles().isEmpty(),"same integrated frame in the modes");
        var visited=new HashSet<Cell>();var todo=new ArrayDeque<Cell>();todo.add(new Cell(0,1,0));
        while(!todo.isEmpty()){
            Cell v=todo.remove();if(!visited.add(v))continue;
            for(var d:new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}) {
                var k=new Cell(v.x()+d[0],v.y()+d[1],v.z()+d[2]);if(p.frame().containsKey(k)&&!visited.contains(k))todo.add(k);
            }
        }
        ok(visited.equals(p.frame().keySet()),"face-connected whole cargo body");
        ok(p.frame().values().stream().filter(q->q==Material.BARREL).count()==2,"two barrel docks");
        var cogs=new HashSet<Cell>();
        for(var w:p.axles()){
            ok(cogs.add(w.cog())&&!p.frame().containsKey(w.cog()),"four independent cogs outside frame");
            ok(Math.abs(w.cog().x())==2&&Math.abs(w.frame().x())==1&&w.cog().z()==w.frame().z()&&w.cog().y()==w.frame().y(),"aligned world-X hinge");
            ok(p.frame().get(w.frame())==Material.SHAFT,"axle on actual wooden shaft");
        }
        ok(p.mounts().get("drawbar_left").z()==-4&&p.mounts().get("drawbar_right").z()==-4,"hitch forward");
        System.out.println("PASS 32 connected wagon blocks, 2 real barrel docks, 4 separate symmetric cogs and X-axis anchors.");
    }
}

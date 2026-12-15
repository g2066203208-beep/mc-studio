package dev.realwalkers.wagon;

import java.util.*;
/** Canonical relative cargo cart construction: front is world negative Z; wheel axle is X. */
public final class WagonBodyLayout {
    public enum Material {FRAME,RAIL,SHAFT,BARREL}
    public record Cell(int x,int y,int z) {}
    public record Axle(String id,Cell frame,Cell cog,double anchorX) {}
    public record Plan(Map<Cell,Material> frame,List<Axle> axles,Map<String,Cell> mounts) {}
    private WagonBodyLayout(){}
    public static Plan plan(boolean withCogs) {
        var f=new LinkedHashMap<Cell,Material>();
        for(int z=-2;z<=2;z++) for(int x=-1;x<=1;x++)f.put(new Cell(x,1,z),Material.FRAME);
        for(int x:new int[]{-1,1})for(int z=0;z<=2;z++)f.put(new Cell(x,2,z),Material.RAIL);
        f.put(new Cell(0,2,2),Material.RAIL);f.put(new Cell(0,2,0),Material.BARREL);f.put(new Cell(0,2,1),Material.BARREL);
        for(int x:new int[]{-1,1})for(int z=-4;z<=-3;z++)f.put(new Cell(x,1,z),Material.FRAME);
        var a=new ArrayList<Axle>();
        for(int x:new int[]{-1,1})for(int z:new int[]{-2,2}){
            var cell=new Cell(x,0,z);f.put(cell,Material.SHAFT);
            if(withCogs)a.add(new Axle((x<0?"left_":"right_")+(z<0?"front":"rear"),cell,new Cell(2*x,0,z),x<0?x:x+1));
        }
        var mounts=new LinkedHashMap<String,Cell>();
        mounts.put("drawbar_left",new Cell(-1,1,-4));mounts.put("drawbar_right",new Cell(1,1,-4));
        mounts.put("cargo_forward",new Cell(0,2,0));mounts.put("cargo_rear",new Cell(0,2,1));
        return new Plan(Collections.unmodifiableMap(f),List.copyOf(a),Collections.unmodifiableMap(mounts));
    }
}

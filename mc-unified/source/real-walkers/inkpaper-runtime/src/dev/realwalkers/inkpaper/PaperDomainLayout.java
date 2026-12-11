package dev.realwalkers.inkpaper;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** Bounded projection of the user's artwork, not a world edit. */
final class PaperDomainLayout {
    static final int MAX_DOTS=128,DURATION=20*12;
    record Dot(Vec3 center,int swatch){}
    static List<Dot> at(List<Dot> artwork,Vec3 center){
        if(artwork.isEmpty()||!finite(center))return List.of();
        var input=artwork.subList(Math.max(0,artwork.size()-MAX_DOTS),artwork.size());
        var lo=new Vec3(Double.MAX_VALUE,Double.MAX_VALUE,Double.MAX_VALUE);
        var hi=lo.scale(-1);
        for(var dot:input){
            if(!finite(dot.center)||dot.swatch<0||dot.swatch>5)return List.of();
            var p=dot.center;
            lo=new Vec3(Math.min(lo.x,p.x),Math.min(lo.y,p.y),Math.min(lo.z,p.z));
            hi=new Vec3(Math.max(hi.x,p.x),Math.max(hi.y,p.y),Math.max(hi.z,p.z));
        }
        var delta=hi.subtract(lo);var origin=lo.add(delta.scale(.5));
        var span=Math.max(delta.x,Math.max(delta.y,delta.z));
        var scale=Math.min(6.,8./Math.max(1.,span));
        var out=new ArrayList<Dot>(input.size());
        for(var dot:input)out.add(new Dot(center.add(dot.center.subtract(origin).scale(scale)),dot.swatch));
        return List.copyOf(out);
    }
    private static boolean finite(Vec3 p){return p!=null&&Double.isFinite(p.x)&&Double.isFinite(p.y)&&Double.isFinite(p.z);}
    private PaperDomainLayout(){}
}

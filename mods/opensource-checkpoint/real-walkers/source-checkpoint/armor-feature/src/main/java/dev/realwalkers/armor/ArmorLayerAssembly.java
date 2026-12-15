package dev.realwalkers.armor;

import java.util.*;
import static dev.realwalkers.armor.ArmorWhiteModel.*;

/** Conservative rest-pose clearance; open shells still reserve their volume. */
final class ArmorLayerAssembly {
    static final double CLEARANCE=.09;
    private ArmorLayerAssembly(){}
    private record Box(double x,double y,double z,double a,double b,double c) {
        static Box of(Part p){
            double r=Math.toRadians(p.turn()), i=Math.abs(Math.cos(r)), j=Math.abs(Math.sin(r));
            return new Box(p.x(),p.y(),p.z(),(i*p.dx()+j*p.dy())/2,(j*p.dx()+i*p.dy())/2,p.dz()/2);
        }
        boolean blocks(Box o){
            return Math.abs(x-o.x)<a+o.a+CLEARANCE &&
                   Math.abs(y-o.y)<b+o.b+CLEARANCE &&
                   Math.abs(z-o.z)<c+o.c+CLEARANCE;
        }
    }
    record Layers(List<Part> base,List<Part> plates,List<Part> hanging,List<String> omitted) {
        List<Part> parts(){
            var all=new ArrayList<>(base);
            all.addAll(plates);all.addAll(hanging);return all;
        }
    }
    static boolean blocked(Part a, Part b){return Box.of(a).blocks(Box.of(b));}
    static Layers build(List<Part> base,List<Part> plates,List<Part> hanging){
        var accepted=new ArrayList<>(base);
        var omitted=new ArrayList<String>();
        var p=append(accepted,plates,omitted);
        var h=append(accepted,hanging,omitted);
        return new Layers(List.copyOf(base),p,h,List.copyOf(omitted));
    }
    private static List<Part> append(List<Part> occupied,List<Part> candidates,List<String> omitted){
        var result=new ArrayList<Part>();
        for(Part part:candidates){
            Part fitted=null;
            for(int i=0;i<=12;i++){
                double dir=part.id().contains("mantle")||part.id().contains("pile")||part.id().equals("head.hood_tail")?1:-1;
                boolean crown=part.id().equals("head.ridge");
                Part trial=i==0?part:new Part(part.id(),part.slot(),part.purpose(),part.shape(),
                    part.x(),part.y()+(crown?.25*i:0),part.z()+(crown?0:dir*.25*i),part.dx(),part.dy(),part.dz(),part.turn(),part.omittedFace());
                if(occupied.stream().noneMatch(old->blocked(trial,old))){fitted=trial;break;}
            }
            if(fitted==null)omitted.add(part.id());
            else{occupied.add(fitted);result.add(fitted);}
        }
        return List.copyOf(result);
    }
}

package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.CapitalCarriageRoutes.*;
/** Round verified carriage bends; never carve or cross a disputed cell. */
public final class CapitalCarriageCorners {
    private CapitalCarriageCorners(){}
    public record Route(List<Point> points,List<Point> unrounded){
        public Route{points=List.copyOf(points);unrounded=List.copyOf(unrounded);}
    }
    public static Route round(List<Point> input,int min,int desired,Ground liveSurface){
        if(min<2||desired<min||desired>8||input.size()<2)throw new IllegalArgumentException("turn radius");
        var corners=new ArrayList<Integer>();
        for(int i=1;i<input.size();i++){
            var a=input.get(i-1);var b=input.get(i);
            if(!oneStep(a,b))throw new IllegalArgumentException("non-consecutive center");
            if(i<input.size()-1&&(b.x()-a.x()!=input.get(i+1).x()-b.x()||b.z()-a.z()!=input.get(i+1).z()-b.z()))
                corners.add(i);
        }
        var out=new ArrayList<Point>();var unresolved=new ArrayList<Point>();
        int used=0;
        for(int j=0;j<corners.size();j++){
            int i=corners.get(j),n=j+1<corners.size()?corners.get(j+1):input.size()-1;
            int r=Math.min(desired,Math.min(i-used,(n-i)/2));
            List<Point> elbow=null;
            while(r>=min){var arc=bend(input.get(i-r),input.get(i),input.get(i+r),liveSurface);
                if(!arc.isEmpty()){elbow=arc;break;}r--;}
            if(elbow==null){unresolved.add(input.get(i));continue;}
            for(int k=used;k<i-r;k++)append(out,input.get(k));
            for(var x:elbow)append(out,x);
            used=i+r+1;
        }
        for(int k=used;k<input.size();k++)append(out,input.get(k));
        return new Route(out,unresolved);
    }
    private static void append(List<Point> p,Point a){if(p.isEmpty()||!p.getLast().equals(a))p.add(a);}
    private static boolean oneStep(Point a,Point b){return Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z())==1;}
    private static List<Point> bend(Point in,Point corner,Point out,Ground g){
        if(in.x()!=corner.x()&&in.z()!=corner.z()||corner.x()!=out.x()&&corner.z()!=out.z()||
           in.x()==out.x()||in.z()==out.z())return List.of();
        int r=Math.abs(in.x()-corner.x())+Math.abs(in.z()-corner.z());
        var arc=new ArrayList<Point>();
        for(int step=0;step<=8*r;step++){
            double t=step/(8.0*r),u=1-t;
            var at=new Point((int)Math.round(u*u*in.x()+2*u*t*corner.x()+t*t*out.x()),
                             (int)Math.round(u*u*in.z()+2*u*t*corner.z()+t*t*out.z()));
            // The steering curve changes headings; validate a centered 5×5 swept support/no-collision
            // patch for each sample. Failure does not cut a building or mark the bend drivable.
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)if(g.price(at.x()+dx,at.z()+dz)<=0)return List.of();
            append(arc,at);
        }
        return List.copyOf(arc);
    }
}

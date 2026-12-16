package dev.realwalkers.territory;

import java.util.ArrayList;
import java.util.List;

/** Tangent circular fillets, not right-angle staircase centerlines. */
public final class FactionRoadAlignment {
    public record Mark(double x,double z,boolean bend) {}
    private FactionRoadAlignment(){}
    public static List<Mark> sample(FactionRoadGraph.Link link,List<TerritoryHundredPlan.Claim> claims){
        var path=link.points();
        var out=new ArrayList<Mark>();
        Mark from=mark(path.getFirst());
        out.add(from);
        for(int i=1;i+1<path.size();i++){
            var p=path.get(i-1);var o=path.get(i);var q=path.get(i+1);
            int ux=Integer.signum(o.x()-p.x()),uz=Integer.signum(o.z()-p.z());
            int vx=Integer.signum(q.x()-o.x()),vz=Integer.signum(q.z()-o.z());
            int a=Math.abs(o.x()-p.x())+Math.abs(o.z()-p.z());
            int b=Math.abs(q.x()-o.x())+Math.abs(q.z()-o.z());
            List<Mark> arc=List.of();
            if(ux*vx+uz*vz==0){
                for(double r=Math.min(24,Math.min(a,b)*.425);r>=4;r*=.68){
                    var candidate=new ArrayList<Mark>();
                    double cx=o.x()-ux*r+vx*r,cz=o.z()-uz*r+vz*r;
                    int n=(int)Math.ceil(Math.PI*r/.95);
                    for(int j=0;j<=n;j++){
                        double angle=Math.PI/2*j/n;
                        candidate.add(new Mark(cx+r*(ux*Math.sin(angle)-vx*Math.cos(angle)),
                            cz+r*(uz*Math.sin(angle)-vz*Math.cos(angle)),true));
                    }
                    if(candidate.stream().allMatch(m->clear(m,link,claims))){arc=candidate;break;}
                }
            }
            if(arc.isEmpty()){
                var corner=mark(o);line(out,from,corner);from=corner;
            }else{
                line(out,from,arc.getFirst());out.addAll(arc);from=arc.getLast();
            }
        }
        line(out,from,mark(path.getLast()));
        return List.copyOf(out);
    }
    private static void line(List<Mark> out,Mark a,Mark b){
        int n=Math.max(1,(int)Math.ceil(Math.hypot(b.x-a.x,b.z-a.z)/.51));
        for(int i=1;i<=n;i++){double t=(double)i/n;out.add(new Mark(a.x+(b.x-a.x)*t,a.z+(b.z-a.z)*t,false));}
    }
    private static Mark mark(FactionRoadGraph.Point p){return new Mark(p.x(),p.z(),false);}
    private static boolean clear(Mark m,FactionRoadGraph.Link l,List<TerritoryHundredPlan.Claim> claims){
        for(var c:claims){
            if(c.id().equals(l.from())||c.id().equals(l.to()))continue;
            double dx=m.x-Math.clamp(m.x,c.minX()*16.0,(c.maxX()+1)*16.0-1);
            double dz=m.z-Math.clamp(m.z,c.minZ()*16.0,(c.maxZ()+1)*16.0-1);
            if(dx*dx+dz*dz<8.6*8.6)return false;
        }
        return true;
    }
}

package dev.realwalkers.inkpaper;

/** Developable sheet: two coplanar pieces until the single crease crosses a block edge. */
final class PaperCrease {
    record V(double x,double y,double z) {
        V add(V q){return new V(x+q.x,y+q.y,z+q.z);}
        V scale(double s){return new V(x*s,y*s,z*s);}
        double dot(V q){return x*q.x+y*q.y+z*q.z;}
        V cross(V q){return new V(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
    }
    static final V UP=new V(0,1,0);
    static V normal(WallWalk.Face f){return new V(f.x,f.y,f.z);}
    record Map(V seam,V oldNormal,V newNormal,V crossAxis,double center,boolean vertical,double sign){
        double split(){return (vertical?1:0)-center/sign;}
        boolean before(double x,double y){return center+sign*(vertical?y-1:x)<=0;}
        V point(double x,double y,boolean first,double offset){
            double t=center+sign*(vertical?y-1:x);
            V side=vertical?crossAxis.scale(x):crossAxis.scale(y);
            return seam.add(side).add(first?newNormal.scale(t):oldNormal.scale(-t))
                .add((first?oldNormal:newNormal).scale(offset));
        }
    }
    static Map vertical(WallWalk.Fold f,double progress,double gap){
        V old=normal(f.wall()),next=normal(f.floor());
        V seam=new V(f.edge().x()+.5,f.edge().y()+.5,f.edge().z()+.5)
            .add(old.add(next).scale(.5+gap));
        return new Map(seam,old,next,UP.cross(old),ease(progress,1+gap),true,next.y);
    }
    static Map lateral(WallWalk.Anchor a,WallWalk.Anchor b,double feet,double progress,double gap){
        V old=normal(a.normal()),next=normal(b.normal());
        V seam=new V(a.wall().x()+.5,feet,a.wall().z()+.5).add(old.add(next).scale(.5+gap));
        return new Map(seam,old,next,UP,ease(progress,.5+gap),false,UP.cross(old).dot(next));
    }
    static Map horizontalSide(WallWalk.Fold f,WallWalk.Face to,double progress,double gap){
        V old=normal(f.floor()),next=normal(to),original=normal(f.wall());
        V up=original.scale(-f.floor().y);
        double sign=UP.cross(original).dot(next);
        if(Math.abs(sign)!=1)throw new IllegalArgumentException("not a lateral side of the horizontal sheet");
        V feet=vertical(f,1,gap).point(0,0,false,0);
        return new Map(feet.add(next.scale(.5+gap)),old,next,up,ease(progress,.5+gap),false,sign);
    }
    private static double ease(double p,double half){p=Math.clamp(p,0,1);return (2*p*p*(3-2*p)-1)*half;}
    private PaperCrease(){}
}

package dev.cloudwindow;

import dev.ryanhcode.sable.companion.math.Pose3d;
import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import java.util.List;

import static dev.cloudwindow.ShipPortalSpan.*;

public final class SablePortalBakedBridgePoseCheck {
    public static void main(String... args){
        double x=29_125_087.5,z=-28_650_032.5;
        var pose=new Pose3d(new Vector3d(14.25,127.4,-32.6),new Quaterniond().rotationZ(.52),
            new Vector3d(x,28,z),new Vector3d(1,1,1));
        var m=pose.bakeIntoMatrix(new Matrix4d());
        var nativeCorner=pose.transformPosition(new Vector3d(x-.5,28.3,z+.2));
        var renderedCorner=m.transformPosition(new Vector3d(x-.5,28.3,z+.2));
        if(renderedCorner.distance(nativeCorner)>2e-8)throw new AssertionError("different Sable transform");
        var capture=new ShipPortalBakedRenderer.Capture(v->{
            var p=m.transformPosition(new Vector3d(x+v.x(),28+v.y(),z+v.z()));
            return new V(p.x,p.y,p.z);
        },n->n);
        for(float[] v:new float[][]{{-.5f,-.5f,0},{.5f,-.5f,0},{.5f,.5f,0},{-.5f,.5f,0}})
            capture.addVertex(v[0],v[1],v[2]).setUv(v[0]+.5f,v[1]+.5f);
        var halves=ShipPortalBakedRenderer.split(capture.finish().getFirst(),new Aperture(Axis.Y,127.4,1,new V(0,192,0)));
        if(halves.source().size()<3||halves.target().size()<3)throw new AssertionError("not split");
        var topInView=halves.target().stream().map(v->v.shift(new V(0,-192,0))).toList();
        List<ShipPortalBakedRenderer.Sample> edge=halves.source().stream().filter(v->v.p().y()==127.4).toList();
        if(edge.size()!=2||edge.stream().anyMatch(v->topInView.stream().noneMatch(t->
            Math.abs(t.p().x()-v.p().x())<1e-8&&Math.abs(t.p().y()-v.p().y())<1e-8&&Math.abs(t.u()-v.u())<1e-8)))
            throw new AssertionError("far half material seam mismatch");
        System.out.println("SablePortalBakedBridgePoseCheck: installed Sable 2.0.6 pose agrees at 29M plot coordinates, rotated quad renders the same seam on both sides");
    }
}

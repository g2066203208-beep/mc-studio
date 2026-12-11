package dev.cloudwindow;

import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Near plane in the destination draw only; the native scene keeps its original projection. */
final class RotatingSeamProjection {
    static Matrix4f clipped(Matrix4f projection,Matrix4f modelView,RotatingSeam.Frame frame,RotatingSeam.Vec eye) {
        var n=frame.intoTarget();
        double eyeDepth=frame.depth(eye);
        // A thin grazing band is deliberately skipped in this opt-in prototype.
        if(Math.abs(eyeDepth)<.12)return null;
        double s=eyeDepth<0?1:-1;
        var plane=new Vector4f((float)(s*n.x()),(float)(s*n.y()),(float)(s*n.z()),(float)(s*eyeDepth));
        return clipped(projection,new Matrix4f(modelView).invert().transpose().transform(plane));
    }
    static Matrix4f clipped(Matrix4f projection,Vector4f cameraPlane) {
        var q=new Matrix4f(projection).invert().transform(new Vector4f(
            Math.copySign(1,cameraPlane.x), Math.copySign(1,cameraPlane.y),1,1));
        float dot=cameraPlane.dot(q);
        if(!Float.isFinite(dot)||dot<=1e-5f)return null;
        var c=new Vector4f(cameraPlane).mul(2/dot);
        var p=new Matrix4f(projection);
        return p.m02(c.x-p.m03()).m12(c.y-p.m13()).m22(c.z-p.m23()).m32(c.w-p.m33());
    }
    private RotatingSeamProjection(){}
}

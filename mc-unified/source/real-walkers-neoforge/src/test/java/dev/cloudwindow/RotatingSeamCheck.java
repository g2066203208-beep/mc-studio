package dev.cloudwindow;

import java.util.ArrayList;
import java.util.UUID;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import static dev.cloudwindow.RotatingSeam.*;
import static dev.cloudwindow.ShipPortalSpan.Side.*;

final class RotatingSeamCheck {
    static void check(boolean c){if(!c)throw new AssertionError();}
    static boolean close(double a,double b){return Math.abs(a-b)<1e-7;}
    static ArrayList<Vec> cell(Vec c){
        var out=new ArrayList<Vec>();for(int i=0;i<8;i++)
            out.add(c.add(new Vec((i&1)==0?-1:1,(i&2)==0?-1:1,(i&4)==0?-1:1)));
        return out;
    }
    private static float near(Matrix4f p,Vector4f point){
        var clip=p.transform(new Vector4f(point));
        return clip.z+clip.w;
    }
    private static void projectionClipsMappedPlane(){
        var original=new Matrix4f().perspective(1.2f,16f/9,.05f,256);
        var p=RotatingSeamProjection.clipped(original,new Vector4f(0,0,-1,-3));
        check(p!=null&&near(p,new Vector4f(0,0,-2,1))<0&&near(p,new Vector4f(0,0,-5,1))>0);
        check(Math.abs(near(p,new Vector4f(0,0,-3,1)))<1e-5);
        check(close(original.m02(),0)&&close(original.m12(),0));
        var offset=RotatingSeamProjection.clipped(original,new Vector4f(.5f,0,-1,-3));
        check(offset!=null&&near(offset,new Vector4f(1,0,-2.75f,1))>0);
        check(near(offset,new Vector4f(-1,0,-2.75f,1))<0);
        check(Math.abs(near(offset,new Vector4f(1,0,-2.5f,1)))<1e-5);
        var a=new Vec(0,0,0);
        var plane=new Motion(a,a,a,480,40,40).at(0,0);
        check(RotatingSeamProjection.clipped(original,new Matrix4f(),plane,a)==null);
    }
    public static void main(String[] args){
        projectionClipsMappedPlane();
        var zero=new Vec(0,0,0);
        var motion=new Motion(zero,new Vec(60,100,171),new Vec(0,0,.08),480,52,72);
        var id=UUID.randomUUID();
        var probes=new Vec[]{new Vec(0,-1,0),new Vec(-1,0,0),new Vec(0,1,0),new Vec(1,0,0)};
        check(!split(id,cell(new Vec(0,-1,0)),motion.at(0,0)).mayHandoff());
        for(int i=0;i<4;i++) {
            var f=motion.at(i*120,0);
            check(f.side(f.source().add(probes[i]))==TARGET);
            check(f.side(f.source().add(probes[i].mul(-1)))==SOURCE);
        }
        // Ten-minute simulation with continuous rotation/drift, no rendering or live-game claim.
        for(int tick=0;tick<=12000;tick++){
            var f=motion.at(tick,.25);
            var sameInstant=motion.at(tick,.25);
            check(f.equals(sameInstant));
            check(close(f.intoTarget().dot(f.intoTarget()),1)&&close(f.intoTarget().dot(f.u()),0));
            check(f.side(f.source())==SOURCE&&f.withinAperture(f.corner(1,1)));
            check(!f.withinAperture(f.source().add(f.u().mul(26.01))));
            var p=split(id,cell(f.source()),f);
            check(p.hull().equals(id)&&p.spans()&&!p.mayHandoff());
            check(!split(id,cell(f.source().sub(f.intoTarget().mul(3))),f).mayHandoff());
            check(split(id,cell(f.source().add(f.intoTarget().mul(3))),f).mayHandoff());
            for(var point:p.sourceVertices())check(f.depth(point)<1e-7);
            for(var point:p.targetVertices())check(f.depth(f.toSource(point))> -1e-7);
            var e=f.toSource(f.toTarget(f.corner(-1,-1))).sub(f.corner(-1,-1));
            check(e.dot(e)<1e-12);
            if(tick>0)check(f.intoTarget().dot(motion.at(tick-1,.25).intoTarget())>.9999);
        }
        System.out.println("RotatingSeamCheck PASS: 4 orientations, 12001 moving samples, one hull, two exact clipping sides, bounded aperture, tail-clear and clipped half-spaces.");
    }
}

package dev.cloudwindow;

import dev.cloudwindow.WindowGeometry.Face;
import dev.cloudwindow.WindowGeometry.V;

public final class PairedFacesCheck {
    static void need(boolean b,String m){if(!b)throw new AssertionError(m);}
    public static void main(String[] args){
        var c=new V(0,82,26);
        for(boolean nether:new boolean[]{false,true})for(Face face:Face.values()){
            var p=new PairedFaces.Pair(0,0);
            var outward=face.n;
            var onFace=c.add(outward.mul(PairedFaces.HALF));
            var from=onFace.add(outward.mul(.2));
            var inward=outward.mul(-.5);
            need(PairedFaces.enter(c,from,inward,1,p.mask(nether))==null,"closed");
            p=p.open(nether,face);
            var opposite=PairedFaces.opposite(face);
            need(p.mask(nether)==PairedFaces.bit(face)&&p.mask(!nether)==PairedFaces.bit(opposite),"only corresponding reverse opened");
            need(p.equals(p.open(nether,face)),"idempotent");
            var crossing=PairedFaces.enter(c,from,inward,1,p.mask(nether));
            need(crossing!=null&&crossing.face()==face&&Math.abs(crossing.time()-.4)<1e-8,"continuous approach");
            need(PairedFaces.enter(c,onFace,inward,1,p.mask(nether)).time()==0,"starts exactly on plane");
            need(PairedFaces.enter(c,c,outward.mul(3),1,p.mask(nether))==null,"exit does not recross");
            need(PairedFaces.enter(c,from.add(face.u().mul(2.01)),inward,1,p.mask(nether))==null,"outside the face");
            var target=c.add(new V(5,-26,7));
            var shift=PairedFaces.translation(c,target,face);
            var mapped=onFace.add(shift);
            need(mapped.sub(PairedFaces.opening(target,opposite).origin()).dot(mapped.sub(PairedFaces.opening(target,opposite).origin()))<1e-12,"camera and player map to the opposite plane");
            need(PairedFaces.opening(target,opposite).depth(mapped.add(inward))>0,"preserved motion exits the target plane");
            var sample=PairedFaces.targetBlockSample(PairedFaces.opening(c,face),shift,.5,-.5);
            need(Math.abs(PairedFaces.opening(target,opposite).depth(sample)-.01)<1e-10,"read block from visible target half");
            var roundTrip=mapped.add(PairedFaces.translation(target,c,opposite)).sub(onFace);
            need(roundTrip.dot(roundTrip)<1e-12,"round-trip coordinate identity");
            var back=c.add(opposite.n.mul(2.2));
            need(PairedFaces.enter(c,back,opposite.n.mul(-.5),1,p.mask(!nether)).face()==opposite,"opposite return");
        }
        var exit=PairedFaces.opening(new V(0,0,-4),Face.NORTH);
        var eye=new V(0,0,0);
        var bare=new org.joml.Matrix4f().perspective((float)Math.toRadians(70),1,.05f,100);
        var clip=RotatingSeamProjection.paired(bare,new org.joml.Matrix4f(),exit,eye);
        need(clip!=null,"target clipping projection");
        var before=clip.transform(new org.joml.Vector4f(0,0,-5,1));
        var beyond=clip.transform(new org.joml.Vector4f(0,0,-8,1));
        need(before.z+before.w<0&&beyond.z+beyond.w>0,"clips foreground, retains real target depth");
        var near=clip.transform(new org.joml.Vector4f(-1,0,-7,1));
        var far=clip.transform(new org.joml.Vector4f(-1,0,-14,1));
        need(Math.abs(near.x/near.w)>Math.abs(far.x/far.w),"retains perspective instead of translating a flat image");
        int rim=ApertureSpectrum.sample(1,0,.42),interior=ApertureSpectrum.sample(0,0,.42);
        need((rim>>>24)>(interior>>>24),"edge stays brighter than the opening");
        need(rim!=ApertureSpectrum.sample(1,0,1.5),"animated color");
        need(rim==ApertureSpectrum.sample(1,0,.42),"deterministic");
        System.out.println("12 face/dimension combinations, precise geometry and time-dependent spectrum passed");
    }
}

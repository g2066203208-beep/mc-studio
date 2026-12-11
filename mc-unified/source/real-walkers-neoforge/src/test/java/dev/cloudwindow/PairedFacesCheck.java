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
            var back=c.add(opposite.n.mul(2.2));
            need(PairedFaces.enter(c,back,opposite.n.mul(-.5),1,p.mask(!nether)).face()==opposite,"opposite return");
        }
        int rim=ApertureSpectrum.sample(1,0,.42),interior=ApertureSpectrum.sample(0,0,.42);
        need((rim>>>24)>(interior>>>24),"edge stays brighter than the opening");
        need(rim!=ApertureSpectrum.sample(1,0,1.5),"animated color");
        need(rim==ApertureSpectrum.sample(1,0,.42),"deterministic");
        System.out.println("12 face/dimension combinations, precise geometry and time-dependent spectrum passed");
    }
}

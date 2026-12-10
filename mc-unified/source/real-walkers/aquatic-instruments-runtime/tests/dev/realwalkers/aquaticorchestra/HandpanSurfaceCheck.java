package dev.realwalkers.aquaticorchestra;
import java.util.HashSet;
final class HandpanSurfaceCheck {
    public static void main(String[] ignored){
        var pitch=new HashSet<Integer>();
        int variants=0;
        for(int p=0;p<9;p++){
            double x=HandpanSurface.x(p),z=HandpanSurface.z(p),y=HandpanSurface.PLANE-1.62;
            double norm=Math.sqrt(x*x+y*y+z*z);
            if(HandpanSurface.ray(0,1.62,0,x/norm,y/norm,z/norm)!=p)throw new AssertionError("ray: "+p);
            pitch.add(HandpanSurface.NOTES[p]);variants+=HandpanSurface.variations(HandpanSurface.NOTES[p]);
        }
        if(pitch.size()!=9||variants!=51)throw new AssertionError("sample count");
        if(HandpanSurface.at(0,HandpanSurface.DISTANCE+.32)>=0||
           HandpanSurface.ray(0,1.62,0,0,0,1)>=0||
           HandpanSurface.ray(0,1.62,0,0,-1,0)>=0)throw new AssertionError("gap or invalid ray");
        System.out.println("Handpan 9 direct pitch zones, 51 strike variants and miss checks validated");
    }
}

package dev.realwalkers.aquaticorchestra;

/** Physical hit regions in the plane of the handpan, not mouse buttons mapped to pitches. */
final class HandpanSurface {
    static final double PLANE=.96, DISTANCE=2.32, RING=.60, CENTER_RADIUS=.205, PAD_RADIUS=.167;
    static final int[] NOTES={62,57,64,65,67,69,70,72,74}; // central D, then eight rim zones
    static double x(int pad){return pad==0?0:Math.sin((pad-1)*Math.PI/4)*RING;}
    static double z(int pad){return DISTANCE+(pad==0?0:Math.cos((pad-1)*Math.PI/4)*RING);}
    static int at(double x,double z){
        for(int i=0;i<NOTES.length;i++){
            double dx=x-x(i),dz=z-z(i),r=i==0?CENTER_RADIUS:PAD_RADIUS;
            if(dx*dx+dz*dz<=r*r)return i;
        }
        return -1;
    }
    static int ray(double ox,double oy,double oz,double dx,double dy,double dz){
        if(dy>=-.01)return -1;
        double t=(PLANE-oy)/dy;
        return t<=0||t>5.5?-1:at(ox+t*dx,oz+t*dz);
    }
    static int variations(int midi){
        return switch(midi){case 62->7;case 64,65,67,69->6;case 57,70,72,74->5;default->0;};
    }
    private HandpanSurface(){}
}

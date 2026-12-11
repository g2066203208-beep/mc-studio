package dev.cloudwindow;

/** Keeps fog local to the detached aperture draw. Distances are in destination blocks. */
final class PortalPreviewFog {
    record Range(float start,float end){}
    static Range forTerrain(float start,float end,double eyeY,int surfaceY){
        if(!Double.isFinite(eyeY))return new Range(start,end);
        float falloff=(float)Math.min(448,Math.hypot(Math.abs(eyeY-surfaceY),92));
        if(falloff<=end-12)return new Range(start,end);
        float farStart=Math.max(start,falloff);
        return new Range(farStart,Math.max(end,farStart+32));
    }
    private PortalPreviewFog(){}
}

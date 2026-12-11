package dev.realwalkers.inkpaper;

/** Contact-distance gait keeps the source skin intact; screen-plane left/right swap the leading foot. */
final class PaperGait {
    record Offset(float x,float y){}
    private int direction;
    private double travel;
    void reset(){direction=0;travel=0;}
    void step(double signedMeters){
        if(Math.abs(signedMeters)<1e-4){reset();return;}
        if(Math.abs(signedMeters)>.68){reset();return;} // repositioning is not a step
        int sign=signedMeters>0?1:-1;
        if(sign!=direction){direction=sign;travel=0;}
        travel+=Math.abs(signedMeters);
    }
    Offset leg(boolean localRight){
        if(direction==0)return new Offset(0,0);
        double phase=2*Math.PI*travel/.82;
        boolean lead=localRight==(direction>0);
        double stride=lead?Math.cos(phase):-Math.cos(phase);
        double fade=Math.min(1,travel/.13);
        return new Offset((float)(direction*stride*.071*fade),
            (float)(Math.max(0,(lead?1:-1)*Math.sin(phase))*.056*fade));
    }
}

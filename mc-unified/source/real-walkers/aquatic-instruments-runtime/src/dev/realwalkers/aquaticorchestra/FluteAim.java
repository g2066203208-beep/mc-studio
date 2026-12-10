package dev.realwalkers.aquaticorchestra;

/** Pitch is selected by the player's actual air jet, not by the guide. */
final class FluteAim {
    static final int LO=59,HI=97;
    static final double R=3.70, DX=.204, DY=.365, BASE=1.115;
    private FluteAim(){}
    static int row(int n){return n==59?0:(n-60)/12;}
    static int column(int n){return n==59?-1:(n-60)%12;}
    static double x(int n){return (5.5-column(n))*DX;}
    static double y(int n){return BASE+row(n)*DY;}
    static Spot world(double yaw,double pitch,double eyes){
        if(Math.abs(yaw)>33||Math.abs(pitch)>28)return new Spot(Double.NaN,Double.NaN);
        double xx=-R*Math.tan(Math.toRadians(yaw));
        double yy=eyes-Math.hypot(xx,R)*Math.tan(Math.toRadians(pitch));
        return new Spot(xx,yy);
    }
    record Spot(double x,double y) {
        int midi(){
            if(!Double.isFinite(x)||!Double.isFinite(y))return -1;
            int r=(int)Math.round((y-BASE)/DY);
            int c=(int)Math.round(5.5-x/DX);
            if(r<0||r>3||c<-1||c>11||(c==-1&&r!=0))return -1;
            int n=c<0?59:60+r*12+c;
            if(n>HI)return -1;
            return center(n)<1?n:-1;
        }
        double center(int n){
            return Math.max(Math.abs(x-FluteAim.x(n))/(DX*.405),Math.abs(y-FluteAim.y(n))/(DY*.405));
        }
    }
}

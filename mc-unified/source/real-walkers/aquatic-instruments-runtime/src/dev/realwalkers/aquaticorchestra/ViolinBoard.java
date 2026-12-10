package dev.realwalkers.aquaticorchestra;

final class ViolinBoard {
    static final int[] OPEN={55,62,69,76};
    static final double R=3.25, GAP=.30, NUT=2.10, PLANE=2.95;
    private int idle;
    private float pressure;
    static double x(int s){return (1.5-s)*GAP;}
    static double y(int f){return NUT-PLANE*(1-Math.pow(2,-f/12.));}
    static int finger(double at){
        if(at>NUT+.14||at<y(7)-.075)return -1;
        int n=0; for(int f=1;f<=7;f++)if(Math.abs(at-y(f))<Math.abs(at-y(n)))n=f;
        return n;
    }
    static int mask(double across){
        double a=1.5-across/GAP;
        if(!Double.isFinite(a)||a<-.34||a>3.34)return 0;
        int l=(int)Math.floor(a);
        if(l>=0&&l<3&&Math.abs(a-l-.50)<=.15)return (3<<l);
        return 1<<((int)Math.round(a));
    }
    static boolean has(int s,int f,boolean pizz){
        if(s<0||s>3||f<0||f>7)return false;
        if(!pizz)return s!=1||f!=4;
        return (s!=1||f!=4&&f!=7)&&(s!=3||f<=1);
    }
    boolean stroke(boolean held,int mask,double prev,double now){
        if(!held||mask==0||!Double.isFinite(now)||now<.93||now>2.30){reset();return false;}
        double change=Math.abs(now-prev);
        if(Double.isFinite(prev)&&change>=.0115){
            idle=2;pressure=(float)(.29+.38*Math.min(1,change/.090));
            return true;
        }
        if(idle>0){idle--;pressure*=.80f;return true;}
        reset();return false;
    }
    float pressure(){return pressure;}
    void reset(){idle=0;pressure=0;}
}

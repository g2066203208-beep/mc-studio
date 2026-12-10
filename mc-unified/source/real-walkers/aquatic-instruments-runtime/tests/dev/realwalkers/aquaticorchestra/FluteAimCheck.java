package dev.realwalkers.aquaticorchestra;

public final class FluteAimCheck {
    public static void main(String[] args){
        for(int n=59;n<=97;n++){
            double x=FluteAim.x(n),y=FluteAim.y(n);
            need(new FluteAim.Spot(x,y).midi()==n);
            double yaw=-Math.toDegrees(Math.atan2(x,FluteAim.R));
            double pitch=Math.toDegrees(Math.atan2(1.62-y,Math.hypot(x,FluteAim.R)));
            need(FluteAim.world(yaw,pitch,1.62).midi()==n);
        }
        need(new FluteAim.Spot((FluteAim.x(60)+FluteAim.x(61))/2,FluteAim.y(60)).midi()<0);
        need(new FluteAim.Spot(FluteAim.x(84),(FluteAim.y(84)+FluteAim.y(72))/2).midi()<0);
        need(new FluteAim.Spot(FluteAim.x(84),FluteAim.y(96)).midi()==96);
        need(new FluteAim.Spot(FluteAim.x(86),FluteAim.y(96)).midi()<0);
        need(FluteAim.world(178,0,1.62).midi()<0);
        System.out.println("Flute: 39 world-space tones, independent vertical registers and silent gaps.");
    }
    private static void need(boolean b){if(!b)throw new AssertionError("flute aim rule");}
}

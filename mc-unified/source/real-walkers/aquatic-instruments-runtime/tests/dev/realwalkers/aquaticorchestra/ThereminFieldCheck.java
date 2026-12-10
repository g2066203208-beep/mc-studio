package dev.realwalkers.aquaticorchestra;

public final class ThereminFieldCheck {
    private static void check(boolean x){if(!x)throw new AssertionError();}
    public static void main(String[] args){
        check(ThereminField.ratio(-12)==.5&&ThereminField.ratio(0)==1&&ThereminField.ratio(12)==2);
        check(ThereminField.radius(-4)>ThereminField.radius(-3)&&ThereminField.radius(5)<ThereminField.radius(2));
        check(ThereminField.volume(-30)>.8&&ThereminField.volume(30)==0);
        check(ThereminField.semitones(.8)>0&&ThereminField.semitones(500)==12);
        var demo=new ThereminField.Lesson();demo.reset();
        for(double center:ThereminField.LESSON){
            for(int j=0;j<15;j++)check(!demo.tick(true,center+1));
            for(int j=0;j<8;j++)check(!demo.tick(true,center+.13));
            check(demo.tick(true,center));
            check(!demo.tick(true,center));
            int current=demo.step;
            check(!demo.tick(false,0)&&demo.step==current+1);
        }
        check(demo.finished()&&!demo.tick(true,2));
        System.out.println("Theremin: continuous pitch clamps, monotonic orbit radii, volume independence, three catch/release steps.");
    }
}

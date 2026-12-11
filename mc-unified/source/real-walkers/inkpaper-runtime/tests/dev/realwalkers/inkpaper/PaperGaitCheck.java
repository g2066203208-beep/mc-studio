package dev.realwalkers.inkpaper;
public final class PaperGaitCheck {
    private static void require(boolean value){if(!value)throw new AssertionError();}
    public static void main(String... args){
        var a=new PaperGait();
        a.step(.050);require(a.leg(true).y()>a.leg(false).y());
        a.step(-.050);require(a.leg(false).y()>a.leg(true).y());
        a.step(-.41);require(a.leg(true).y()>a.leg(false).y());
        a.step(0);require(a.leg(true).y()==0&&a.leg(false).x()==0);
        a.step(5);require(a.leg(false).y()==0);
        System.out.println("PaperGaitCheck: leading foot switches on reversal and alternates; still and repositioning are neutral.");
    }
}

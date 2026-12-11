package dev.cloudwindow;

import static dev.cloudwindow.ShipPortalFit.*;
public final class ShipPortalFitCheck {
    private static void require(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        var lower=new Hull(10.15,316,20.12,12.86,318.9,22.88);
        var higher=new Hull(10.19,316.3,20.16,12.91,319.2,22.96);
        OpenCell a=(x,z)->x>=10&&x<=12&&z>=20&&z<=22;
        OpenCell b=(x,z)->a.isOpen(x-100,z-200);
        require(crossing(lower,higher,319,true,.012,a,b,100,200)==Result.READY);
        require(crossing(higher,lower,319,true,.012,a,b,100,200)==Result.NOT_APPROACHING);
        var upper=new Hull(10.15,319.1,20.13,12.79,321.4,22.9);
        var landing=new Hull(10.15,318.9,20.13,12.79,321.2,22.9);
        require(crossing(upper,landing,319,false,.012,a,b,100,200)==Result.READY);
        require(crossing(lower,higher,319,true,.012,(x,z)->a.isOpen(x,z)&&(x!=10||z!=20),b,100,200)==Result.BLOCKED);
        require(crossing(lower,higher,319,true,.012,a,(x,z)->b.isOpen(x,z)&&(x!=111||z!=221),100,200)==Result.BLOCKED);
        require(crossing(lower,higher,319,true,.25,a,b,100,200)==Result.BLOCKED);
        System.out.println("ShipPortalFitCheck: entire swept hull must fit both openings; one obstructed corner blocks it.");
    }
}

package dev.realwalkers;

import java.util.UUID;

/** No world, save or network side effects. */
public final class SeatIconPlinthPolicyTest {
    public static void main(String[] args){
        var owner=new UUID(3,4);var visitor=new UUID(3,5);
        check(SeatIconPlinthPolicy.permitsEdit(owner,false,owner,false),"owner");
        check(!SeatIconPlinthPolicy.permitsEdit(owner,false,visitor,false),"stranger");
        check(SeatIconPlinthPolicy.permitsEdit(owner,false,visitor,true),"operator");
        check(!SeatIconPlinthPolicy.permitsEdit(null,false,visitor,false),"unclaimed");
        check(!SeatIconPlinthPolicy.permitsEdit(owner,true,owner,false),"hall owner locked");
        check(!SeatIconPlinthPolicy.permitsEdit(owner,true,visitor,true),"hall operator cannot use ordinary edit");
        System.out.println("PASS six plinth permission checks");
    }
    private static void check(boolean result,String scenario){if(!result)throw new AssertionError(scenario);}
}

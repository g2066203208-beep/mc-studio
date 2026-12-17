package dev.realwalkers;

import java.util.UUID;

final class SeatIconPlinthPolicy {
    private SeatIconPlinthPolicy(){}
    static boolean permitsEdit(UUID owner,boolean hall,UUID actor,boolean operator){
        return !hall&&(operator||(owner!=null&&owner.equals(actor)));
    }
}

package dev.cloudwindow;

import java.util.UUID;
import net.minecraft.world.phys.Vec3;

public final class DeckSeamContinuityCheck {
    public static void main(String[] args){
        var hull=UUID.randomUUID();
        var another=UUID.randomUUID();
        var previous=new DeckSeamContinuity.Stamp(100,hull,9,Vec3.ZERO);
        var inJump=new Vec3(.05,.7,.1);
        yes(DeckSeamContinuity.veto(previous,101,hull,9,true,true,inJump));
        yes(DeckSeamContinuity.veto(previous,104,hull,9,true,true,inJump));
        no(DeckSeamContinuity.veto(previous,105,hull,9,true,true,inJump));
        no(DeckSeamContinuity.veto(previous,99,hull,9,true,true,inJump));
        no(DeckSeamContinuity.veto(previous,101,another,9,true,true,inJump));
        no(DeckSeamContinuity.veto(previous,101,hull,10,true,true,inJump));
        no(DeckSeamContinuity.veto(previous,101,hull,9,false,true,inJump));
        no(DeckSeamContinuity.veto(previous,101,hull,9,true,false,inJump));
        no(DeckSeamContinuity.veto(previous,101,hull,9,true,true,new Vec3(1.5,.5,1.5)));
        no(DeckSeamContinuity.veto(previous,101,hull,9,true,true,new Vec3(.1,-.5,0)));
        no(DeckSeamContinuity.veto(previous,101,hull,9,true,true,new Vec3(0,Double.NaN,0)));
        System.out.println("DeckSeamContinuityCheck: temporary nonrenewable veto for same hull/epoch and in portal; releases promptly on expiry, walkoff or drop.");
    }
    static void yes(boolean ok){if(!ok)throw new AssertionError("expected veto");}
    static void no(boolean blocked){if(blocked)throw new AssertionError("unexpected veto");}
}

package dev.cloudwindow;

import java.util.UUID;
import net.minecraft.world.phys.Vec3;

public final class DeckSeamGateLeaseCheck {
    public static void main(String[] args){
        var hull=new UUID(0,1);
        var s=new DeckSeamContinuity.Stamp(120,hull,3,Vec3.ZERO);
        var a=new DeckSeamGateLease.Probe(hull,3,true,true,new Vec3(.28,.13,0));
        if(!DeckSeamGateLease.permitsVeto(s,122,a))throw new AssertionError("short lost-contact interval unprotected");
        if(DeckSeamGateLease.permitsVeto(s,125,a))throw new AssertionError("grace renewed without native contact");
        var other=new DeckSeamGateLease.Probe(new UUID(0,2),3,true,true,Vec3.ZERO);
        var clear=new DeckSeamGateLease.Probe(hull,3,false,true,Vec3.ZERO);
        var disembarked=new DeckSeamGateLease.Probe(hull,3,true,false,Vec3.ZERO);
        for(var p:new DeckSeamGateLease.Probe[]{other,clear,disembarked,null})
            if(DeckSeamGateLease.permitsVeto(s,122,p))throw new AssertionError("invalid live context transferred an entity");
        System.out.println("DeckSeamGateLeaseCheck: scoped veto, timeout, tail clearance and walkoff pass.");
    }
}

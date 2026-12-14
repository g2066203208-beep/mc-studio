package dev.realwalkers.blessing;

public final class RagdollTetherCheck {
    public static void main(String[] args) {
        require(RagdollTetherPolicy.canAttach(5.75,7));
        require(!RagdollTetherPolicy.canAttach(5.751,0));
        require(!RagdollTetherPolicy.canAttach(1,8));
        require(!RagdollTetherPolicy.canAttach(Double.NaN,0));
        require(RagdollTetherPolicy.mustRelease(10.01));
        require(!RagdollTetherPolicy.mustRelease(10));
        require(RagdollTetherPolicy.deltaSpeed(2.5,-100)==0);
        require(RagdollTetherPolicy.deltaSpeed(2.75,-100)==0);
        require(RagdollTetherPolicy.deltaSpeed(5,0)>0);
        require(RagdollTetherPolicy.deltaSpeed(5,30)==0);
        require(RagdollTetherPolicy.deltaSpeed(5,-20)==.55);
        require(RagdollTetherPolicy.deltaSpeed(11,-20)==0);
        require(RagdollTetherPolicy.deltaSpeed(6,Double.NaN)==0);
        System.out.println("Ragdoll tether: 13 policy checks passed.");
    }
    static void require(boolean ok) {if(!ok)throw new AssertionError();}
}

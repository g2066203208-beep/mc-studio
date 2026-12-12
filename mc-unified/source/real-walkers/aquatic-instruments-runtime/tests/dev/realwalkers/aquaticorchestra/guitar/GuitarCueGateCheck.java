package dev.realwalkers.aquaticorchestra.guitar;

public final class GuitarCueGateCheck {
    private static void expect(GuitarCueGate.Outcome type,int t,long aim){
        var got=GuitarCueGate.check(t,100,aim);
        if(got!=type)throw new AssertionError(got+" at "+t+" for input "+aim);
    }
    public static void main(String[] args){
        expect(GuitarCueGate.Outcome.WAIT,99,99);
        expect(GuitarCueGate.Outcome.WAIT,100,Long.MIN_VALUE);
        expect(GuitarCueGate.Outcome.WAIT,101,97);
        expect(GuitarCueGate.Outcome.MISS,102,Long.MIN_VALUE);
        expect(GuitarCueGate.Outcome.HIT,100,98);
        expect(GuitarCueGate.Outcome.HIT,102,102);
        expect(GuitarCueGate.Outcome.MISS,103,100);
        expect(GuitarCueGate.Outcome.MISS,102,103);
        System.out.println("All eight aim, silence and expiry cases passed.");
    }
}

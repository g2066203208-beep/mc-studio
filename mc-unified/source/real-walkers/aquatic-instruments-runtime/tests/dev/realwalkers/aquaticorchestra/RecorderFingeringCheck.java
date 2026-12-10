package dev.realwalkers.aquaticorchestra;
public class RecorderFingeringCheck {
    public static void main(String[] args){
        need(RecorderFingering.pitches().length==17);
        need(RecorderFingering.midi(RecorderFingering.code("C123467"))==77);
        need(RecorderFingering.midi(RecorderFingering.code("C1234"))<0);
        need(RecorderFingering.midi(RecorderFingering.code("Q12345"))==88);
        need(RecorderFingering.midi(RecorderFingering.code("O"))<0);
        int c=RecorderFingering.code("O12345");
        c=RecorderFingering.toggle(c,0);need(RecorderFingering.midi(c)==76);
        c=RecorderFingering.toggle(c,0);need(RecorderFingering.midi(c)==88);
        c=RecorderFingering.toggle(c,0);need(RecorderFingering.midi(c)==-1);
        for(int midi:RecorderFingering.pitches())need(RecorderFingering.midi(RecorderFingering.ofNote(midi))==midi);
        System.out.println("Recorder: 17 documented Baroque fingerings, thumb 3 states, invalid combinations silent.");
    }
    static void need(boolean req){if(!req)throw new AssertionError("recorder policy");}
}

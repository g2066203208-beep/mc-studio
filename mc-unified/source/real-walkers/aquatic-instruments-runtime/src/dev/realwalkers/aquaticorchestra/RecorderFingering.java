package dev.realwalkers.aquaticorchestra;

import java.util.Map;
import java.util.LinkedHashMap;

/** Baroque soprano fingerings; 0 is the back thumb hole, 1–7 are front holes. */
final class RecorderFingering {
    private static final Map<Integer,Integer> NOTES = new LinkedHashMap<>();
    private static final Map<Integer,Integer> BY_MIDI = new LinkedHashMap<>();
    private static final int[] POW = {1,3,9,27,81,243,729,2187};
    static {
        // Covered front holes, plus closed (C), quarter-open (Q) or open (O) thumb.
        // https://www.yamaha.com/en/musical_instrument_guide/recorder/play/play002.html
        put(72,"C1234567"); put(74,"C123456"); put(76,"C12345");
        put(77,"C123467"); put(78,"C12356"); put(79,"C123"); put(80,"C12456");
        put(81,"C12"); put(82,"C134"); put(83,"C1"); put(84,"C2");
        put(85,"O12"); put(86,"O2"); put(88,"Q12345"); put(89,"Q12346");
        put(91,"Q123"); put(93,"Q12");
    }
    private static void put(int midi,String holes) {
        int code=code(holes);
        if(NOTES.put(code,midi)!=null)throw new IllegalArgumentException("ambiguous fingering "+holes);
        BY_MIDI.put(midi,code);
    }
    static int code(String holes) {
        int n=holes.charAt(0)=='C'?1:holes.charAt(0)=='Q'?2:0;
        for(int i=1;i<holes.length();i++)n+=POW[holes.charAt(i)-'0'];
        return n;
    }
    static int state(int code,int hole){return code/POW[hole]%3;}
    static int toggle(int code,int hole){
        int old=state(code,hole);
        return code+(old==0||hole==0&&old==1?1:-old)*POW[hole];
    }
    static int ofNote(int midi){return BY_MIDI.getOrDefault(midi,-1);}
    static int midi(int code){return NOTES.getOrDefault(code,-1);}
    static int[] pitches(){return BY_MIDI.keySet().stream().mapToInt(Integer::intValue).toArray();}
    private RecorderFingering(){}
}

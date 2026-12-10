package dev.realwalkers.aquaticorchestra;

/** B-flat trumpet, concert pitch. 1/2/3 lower a tone/semitone/minor third. */
final class TrumpetFingering {
    static final int LOW=52,HIGH=87;
    private static final int[] OPEN={58,65,70,74,77,82,86,89};
    static int bands(){return OPEN.length;}
    static int actual(int register,int valves){
        if(register<0||register>=OPEN.length||valves<0||valves>7)throw new IllegalArgumentException();
        return OPEN[register]-((valves&1)!=0?2:0)-((valves&2)!=0?1:0)-((valves&4)!=0?3:0);
    }
    static boolean has(int midi){return midi>=LOW&&midi<=HIGH;}
    static String label(int n){
        return new String[]{"C","C♯","D","E♭","E","F","F♯","G","A♭","A","B♭","B"}[Math.floorMod(n,12)]+(Math.floorDiv(n,12)-1);
    }
    private TrumpetFingering(){}
}

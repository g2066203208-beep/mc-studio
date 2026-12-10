package dev.realwalkers.aquaticorchestra;

/** Written, not concert, pitches. One standard fingering per note. */
final class SaxFingering {
    private static final int[] TRANSPOSE={2,9,14,21};
    static final int FIRST=57,LAST=90;
    // Stable display IDs; false-space-specific alternative fingerings are not used.
    enum Key {
        B("B",true), A("A",true), G("G",true), OCT("8va",true),
        BIS("Bis",true), GSH("G#",true), CSH("低C#",true),
        LOW_B("低B",true), LOW_BB("低B♭",true), LOW_A("低A",true),
        PALM_D("高D",true), PALM_EB("高E♭",true), PALM_F("高F",true),
        F("F",false), E("E",false), D("D",false), C("低C",false),
        EB("低E♭",false), SIDE_BB("侧B♭",false), SIDE_E("高E",false), HIGH_FSH("高F#",false), FRONT_F("前F",true);
        final String label; final boolean left;
        Key(String label,boolean left){this.label=label;this.left=left;}
        int bit(){return 1<<ordinal();}
    }
    static int written(int voice,int midi){
        if(voice<0||voice>=TRANSPOSE.length)throw new IllegalArgumentException("voice");
        return midi+TRANSPOSE[voice];
    }
    static int keys(int voice,int midi){return writtenKeys(written(voice,midi));}
    static int concertForKeys(int voice,int fingers){
        for(int n=SaxChart.lo(voice);n<=SaxChart.hi(voice);n++)if(keys(voice,n)==fingers)return n;
        return -1;
    }
    static String noteName(int midi){
        return new String[]{"C","C♯","D","E♭","E","F","F♯","G","A♭","A","B♭","B"}[Math.floorMod(midi,12)]+(Math.floorDiv(midi,12)-1);
    }
    private static int m(Key... k){int r=0;for(Key x:k)r|=x.bit();return r;}
    private static final int ABC=m(Key.B,Key.A,Key.G), MAIN=ABC|m(Key.F,Key.E,Key.D);
    static int writtenKeys(int n){
        // Core routes are derived from the standard diagram, not from chromatic sample IDs.
        if(n< FIRST||n>LAST)return -1;
        if(n==57)return MAIN|m(Key.C,Key.LOW_BB,Key.LOW_A);
        if(n==58)return MAIN|m(Key.C,Key.LOW_BB);
        if(n==59)return MAIN|m(Key.C,Key.LOW_B);
        if(n==60)return MAIN|m(Key.C);
        if(n==61)return MAIN|m(Key.C,Key.CSH);
        if(n==73)return 0;
        if(n==85)return m(Key.OCT);
        if(n>=86)return switch(n){
            case 86 -> m(Key.OCT,Key.PALM_D);
            case 87 -> m(Key.OCT,Key.PALM_D,Key.PALM_EB);
            case 88 -> m(Key.OCT,Key.PALM_D,Key.PALM_EB,Key.SIDE_E);
            case 89 -> m(Key.OCT,Key.PALM_D,Key.PALM_EB,Key.PALM_F,Key.SIDE_E);
            case 90 -> m(Key.OCT,Key.FRONT_F,Key.A,Key.HIGH_FSH);
            default -> -1;
        };
        int k=(n>=74?n-12:n);
        int r=switch(k){
            case 62 -> MAIN;
            case 63 -> MAIN|m(Key.EB);
            case 64 -> ABC|m(Key.F,Key.E);
            case 65 -> ABC|m(Key.F);
            case 66 -> ABC|m(Key.E);
            case 67 -> ABC;
            case 68 -> ABC|m(Key.GSH);
            case 69 -> m(Key.B,Key.A);
            case 70 -> m(Key.B,Key.A,Key.SIDE_BB);
            case 71 -> m(Key.B);
            case 72 -> m(Key.A);
            default -> -1;
        };
        if(r<0)return r;
        return n>=74?r|m(Key.OCT):r;
    }
    private SaxFingering(){}
}

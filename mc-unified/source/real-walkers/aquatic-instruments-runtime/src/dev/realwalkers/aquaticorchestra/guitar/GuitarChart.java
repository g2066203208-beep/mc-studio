package dev.realwalkers.aquaticorchestra.guitar;

import java.util.List;

/** Original Tideglass test arrangement; source guitar_charts/tideglass.guitar.json. */
public final class GuitarChart {
    public static final int LEAD=42, FIRST=46, END=161;
    public record Note(int string,int fret,int midi) {}
    public record Cue(int tick,int lane,boolean shortNote,Note[] notes) {}
    private static final int[] GUITAR={64,59,55,50,45,40}, BASS={43,38,33,28};
    private static Cue cue(int instrument, int eighth, int lane,int... sf){
        var tuning=instrument==2?BASS:GUITAR;
        var notes=new Note[sf.length/2];
        for(int i=0;i<notes.length;i++){
            int string=sf[2*i],fret=sf[2*i+1];
            notes[i]=new Note(string,fret,tuning[string-1]+fret);
        }
        return new Cue(FIRST+(int)Math.round(eighth*6.25),lane,eighth%8==2||eighth%8==3,notes);
    }
    public static final List<Cue> SCORE=List.of(
        cue(0,0,3,5,0,4,2,3,2,2,1,1,0),cue(0,2,2,2,1),
        cue(0,3,2,1,0),cue(0,4,1,1,3),cue(0,6,2,1,0,2,1),
        cue(0,8,3,6,3,5,2,4,0,3,0,2,0,1,3),cue(0,10,4,3,0),
        cue(0,11,3,2,0),cue(0,12,1,1,3),cue(0,14,2,2,0,3,0));
    // A playable four-string bass accompaniment, not a six-string chart transposed.
    public static final List<Cue> BASS_SCORE=List.of(
        cue(2,0,3,3,0),cue(2,2,2,2,2),cue(2,3,2,3,3),cue(2,4,1,2,5),cue(2,6,2,2,2),
        cue(2,8,3,4,3),cue(2,10,4,3,2),cue(2,11,3,2,0),cue(2,12,1,2,5),cue(2,14,2,2,0));
    public static List<Cue> score(int instrument){return instrument==2?BASS_SCORE:SCORE;}
    private GuitarChart(){}
}

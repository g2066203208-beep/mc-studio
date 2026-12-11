package dev.realwalkers.aquaticorchestra;

/** Read-only sizes and active marker for the 3D chart. No input or scoring effects. */
final class HornEchoPlate {
    static final int TILE_WIDTH=18;
    private HornEchoPlate(){}
    static int tileLeft(int index){
        if(index<0||index>=10)throw new IllegalArgumentException("chart tile");
        return -104+index*21+(index>=5?8:0);
    }
    static int activeIndex(HornEchoGuide.Cue[] notes,HornEchoGuide.Cue active){
        if(active==null)return -1;
        for(int i=0;i<notes.length;i++)if(active.equals(notes[i]))return i;
        return -1;
    }
}

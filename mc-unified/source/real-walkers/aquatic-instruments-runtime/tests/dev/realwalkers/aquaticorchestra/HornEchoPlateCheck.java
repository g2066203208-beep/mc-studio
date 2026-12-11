package dev.realwalkers.aquaticorchestra;
public final class HornEchoPlateCheck {
    public static void main(String[] args){
        var notes=HornEchoGuide.cues();
        if(notes.length!=10||HornEchoPlate.activeIndex(notes,null)!=-1)throw new AssertionError();
        int previous=-112;
        for(int i=0;i<notes.length;i++){
            int start=HornEchoPlate.tileLeft(i);
            if(start<previous||start+HornEchoPlate.TILE_WIDTH>112)throw new AssertionError("tile overlap");
            if(i==5&&start-previous<10)throw new AssertionError("missing rest gutter");
            if(HornEchoPlate.activeIndex(notes,notes[i])!=i)throw new AssertionError("wrong cue marker");
            previous=start+HornEchoPlate.TILE_WIDTH;
        }
        System.out.println("All 10 tiles fit; repeated notes use their real cue index; rest gutter reserved.");
    }
}

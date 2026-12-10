package dev.realwalkers.aquaticorchestra;

import dev.realwalkers.aquaticorchestra.piano.PianoChart;
import dev.realwalkers.aquaticorchestra.piano.PianoKeys;
import net.minecraft.world.phys.Vec3;
import java.util.HashSet;

public final class PianoChartCheck {
    public static void main(String[] args){
        int whites=0;
        for(int n=21;n<=108;n++)if(PianoChart.natural(n))whites++;
        if(whites!=52||PianoChart.WIDTH!=5||PianoChart.pitch(0)!=21||PianoChart.pitch(51)!=108)
            throw new AssertionError("Full 88 MIDI lanes / normal-width mapping");
        var nets=new PianoChart.Nets();
        for(int i=0;i<50;i++)nets.step(64,false,false);
        for(int n=21;n<=108;n++)if(nets.catchNote(n))throw new AssertionError("passive preview cannot score");
        double l=nets.left,r=nets.right;
        for(int i=0;i<40;i++)nets.step(97,true,false);
        if(nets.left!=l||nets.right<=r)throw new AssertionError("left did not lock independently");
        r=nets.right;
        nets.step(108,false,true);
        if(!nets.glideL)throw new AssertionError("left must catch while gliding");
        for(int i=0;i<80;i++)nets.step(108,false,true);
        if(nets.right!=r||Math.abs(nets.left+5-r)>1e-6)throw new AssertionError("left stops on right outer edge");
        double last=0;int chords=0;
        for(var c:PianoChart.SCORE){
            if(c.tick()<=last)throw new AssertionError("monotonic chart");
            last=c.tick();if(c.notes().length>1)chords++;
            var seen=new HashSet<Integer>();
            for(int n:c.notes())if(n<21||n>108||!seen.add(n))throw new AssertionError("invalid or duplicated MIDI within chord");
        }
        var durations=PianoChart.Duration.values();
        if(durations.length!=7||PianoChart.SCORE.stream().map(PianoChart.Cue::duration).distinct().count()<3)
            throw new AssertionError("Duration is explicit on each cue");
        for(int i=0;i<durations.length;i++){
            var d=durations[i];
            if(d.fishIndex()!=i||d.denominator()!=(1<<i)||d.fishLength()!=PianoChart.WHOLE_LENGTH/(1<<i))
                throw new AssertionError("Fish size must halve by musical duration");
        }
        System.out.println("7 rhythmic fish sizes: whole to 64th, exact successive halving.");
        if(chords<8)throw new AssertionError("expected polyphony");
        int tested=0;
        for(var key:PianoKeys.KEYS){
            var b=key.bounds();
            double x=(b.minX+b.maxX)*.5;
            double z=key.black()?1.105:.995;
            // Black notes have a raised clickable plane; white notes expose
            // the lower front lip below the bank of accidentals.
            var eye=new Vec3(x,1.58,z);
            var end=new Vec3(x,.70,z);
            if(PianoKeys.pickLocal(eye,end,4.0)!=key.midi())
                throw new AssertionError("world ray missed key MIDI "+key.midi());
            if(PianoKeys.pickLocal(eye,end,.01)!=-1)
                throw new AssertionError("edge/collider occlusion must prevent all clicks");
            tested++;
        }
        if(tested!=88)throw new AssertionError("Each A0–C8 key must have an independent hit target");
        System.out.println("Direct 3D ray: 88 individual key hits (A0–C8), raised black-key targets, 88 early occlusion checks.");
        System.out.println("88 MIDI lanes; 52 naturals; 5-white locks, merge, and "+chords+" unique-time chords validated");
    }
}

package dev.reme.livingskin;
import java.util.*;
public final class SkinCoreTest {
    public static void main(String[] args){
        int checks=0;
        for(boolean slim:new boolean[]{false,true}){
            var faces=SkinCore.faces(slim); if(faces.size()!=72)throw new AssertionError("faces");
            BitSet all=new BitSet();int[] src=new int[4096];Arrays.fill(src,0xff345678);
            List<SkinCore.Region> regions=new ArrayList<>();
            for(var f:faces){
                BitSet mask=SkinCore.pixels(f);
                if(mask.cardinality()!=f.w()*f.h()||all.intersects(mask)||mask.length()>4096)throw new AssertionError(f);
                all.or(mask); int[] frame=src.clone();
                int i=mask.nextSetBit(0);frame[i]=0xffabcdef;
                regions.add(new SkinCore.Region(SkinCore.Driver.SLEEP,mask,List.of(src.clone(),frame),100,0));
                checks++;
            }
            SkinCore.validate(src,regions,slim);
            int[] asleep=SkinCore.compose(src,regions,new SkinCore.Input(0,0,0,0,0,false,true));
            int[] awake=SkinCore.compose(src,regions,new SkinCore.Input(0,0,0,0,0,false,false));
            if(!Arrays.equals(src,awake)||Arrays.stream(asleep).filter(v->v==0xffabcdef).count()!=72||src[0]!=0xff345678)throw new AssertionError("compose");
            int[] bad=src.clone();int invalid=all.nextClearBit(0);bad[invalid]=0;
            expectReject(()->SkinCore.validate(src,List.of(new SkinCore.Region(SkinCore.Driver.IDLE,SkinCore.pixels(faces.getFirst()),List.of(bad),100,0)),slim));
            expectReject(()->SkinCore.validate(src,List.of(regions.getFirst(),regions.getFirst()),slim));
            var eyes=new SkinCore.Region(SkinCore.Driver.EYES,SkinCore.pixels(faces.getFirst()),Collections.nCopies(7,src),93,0);
            SkinCore.validate(src,List.of(eyes),slim);
            // At tick 12, blinking is idle; directions must map to documented frame order.
            int[][] eyeCases={{12,0,0,0,0},{12,-45,0,0,1},{12,45,0,0,2},{12,0,-45,0,3},{12,0,45,0,4},{1,45,0,0,5},{2,45,0,0,6},{3,0,-45,0,6},{4,0,45,0,5},{12,0,0,1,6}};
            for(int[] c:eyeCases){
                if(SkinCore.select(eyes,new SkinCore.Input(c[0],0,0,c[1],c[2],false,c[3]!=0))!=c[4])throw new AssertionError(Arrays.toString(c));
                checks++;
            }
            expectReject(()->SkinCore.validate(src,List.of(new SkinCore.Region(SkinCore.Driver.EYES,eyes.mask(),List.of(src),93,0)),slim));
            var delayed=new SkinCore.Region(SkinCore.Driver.EYES,eyes.mask(),eyes.frames(),93,12);
            if(SkinCore.select(delayed,new SkinCore.Input(2,0,0,0,0,false,false))!=0)throw new AssertionError("region offset");
            checks++;
            for(var driver:SkinCore.Driver.values()){
                var r=new SkinCore.Region(driver,SkinCore.pixels(faces.getFirst()),Collections.nCopies(driver==SkinCore.Driver.EYES?7:3,src),93,0);
                for(int t=0;t<300;t++){int n=SkinCore.select(r,new SkinCore.Input(t,37,.2,30,-45,t%10==0,t%20==0));if(n<0||n>=r.frames().size())throw new AssertionError(driver);checks++;}
            }
        }
        int continuous=ContinuousEyeTest.run();
        System.out.println("CONTINUOUS_EYE_PASS checks="+continuous);
        int auto=AutoEyesTest.run();
        System.out.println("AUTO_EYES_PASS checks="+auto);
        int manual=ManualEyesTest.run();
        System.out.println("MANUAL_EYE_PASS checks="+manual);
        int surface=SurfaceMotionTest.run();
        System.out.println("SURFACE_MOTION_PASS checks="+surface);
        int presets=PresetEyesTest.run();
        System.out.println("PRESET_EYES_PASS checks="+presets);
        int corpus=CorpusEyesTest.run();
        System.out.println("CORPUS_EYES_PASS checks="+corpus);
        System.out.println("SKIN_CORE_PASS checks="+(checks+continuous+auto+manual+surface+corpus+presets));
    }
    static void expectReject(Runnable r){try{r.run();}catch(IllegalArgumentException ok){return;}throw new AssertionError("expected rejection");}
}

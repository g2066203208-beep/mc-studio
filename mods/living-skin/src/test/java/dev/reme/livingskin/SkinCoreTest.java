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
            for(var driver:SkinCore.Driver.values()){
                var r=new SkinCore.Region(driver,SkinCore.pixels(faces.getFirst()),List.of(src,src,src),93,0);
                for(int t=0;t<300;t++){int n=SkinCore.select(r,new SkinCore.Input(t,37,.2,30,-45,t%10==0,t%20==0));if(n<0||n>=3)throw new AssertionError(driver);checks++;}
            }
        }
        System.out.println("SKIN_CORE_PASS checks="+checks);
    }
    static void expectReject(Runnable r){try{r.run();}catch(IllegalArgumentException ok){return;}throw new AssertionError("expected rejection");}
}
